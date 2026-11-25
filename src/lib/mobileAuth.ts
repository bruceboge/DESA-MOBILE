import "server-only";
import { createHash, createHmac, randomBytes, randomUUID, timingSafeEqual } from "crypto";
import { createClient, type SupabaseClient } from "@supabase/supabase-js";
import { getSupabaseAdmin, isSupabaseConfigured } from "@/lib/supabaseAdmin";
import { checkRateLimit } from "@/lib/antiSpam";
import { mobileError } from "@/lib/mobileResponses";
import type { NextResponse } from "next/server";

export const MOBILE_ACCESS_TTL_SECONDS = 15 * 60; // 15 minutes
export const MOBILE_IDLE_TIMEOUT_SECONDS = 15 * 60; // 15 minutes
export const MOBILE_ABSOLUTE_TIMEOUT_SECONDS = 8 * 60 * 60; // 8 hours

// Ephemeral fallback signing key only if MOBILE_JWT_SECRET is unset
const fallbackSigningSecret = randomBytes(32).toString("hex");

function getSigningSecret(): string {
  return process.env.MOBILE_JWT_SECRET || fallbackSigningSecret;
}

function getAuthConfig(): { url: string; anonKey: string } {
  const url = process.env.SUPABASE_URL;
  const anonKey = process.env.SUPABASE_ANON_KEY;
  if (!url || !anonKey) {
    throw new Error("Supabase Auth is not configured.");
  }
  return { url, anonKey };
}

function getAllowedAdminEmails(): Set<string> {
  const emails = process.env.ADMIN_EMAILS;
  if (!emails) {
    throw new Error("ADMIN_EMAILS is not configured.");
  }
  const set = new Set(
    emails
      .split(",")
      .map((item) => item.trim().toLowerCase())
      .filter(Boolean)
  );
  if (set.size === 0) {
    throw new Error("ADMIN_EMAILS must contain at least one email address.");
  }
  return set;
}

export function isAllowedMobileAdminEmail(email: string | undefined | null): email is string {
  if (!email) return false;
  return getAllowedAdminEmails().has(email.trim().toLowerCase());
}

function createSupabaseAuthClient(): SupabaseClient {
  const { url, anonKey } = getAuthConfig();
  return createClient(url, anonKey, {
    auth: {
      autoRefreshToken: false,
      detectSessionInUrl: false,
      persistSession: false,
    },
  });
}

export function sha256Hex(value: string): string {
  return createHash("sha256").update(value).digest("hex");
}

interface SignedTokenClaims {
  sub: string;
  email: string;
  fam: string;
  jti: string;
  iat: number;
  exp: number;
  absExp: number;
}

function signAccessToken(claims: SignedTokenClaims): string {
  const header = Buffer.from(JSON.stringify({ alg: "HS256", typ: "JWT" })).toString("base64url");
  const payload = Buffer.from(JSON.stringify(claims)).toString("base64url");
  const sig = createHmac("sha256", getSigningSecret())
    .update(`${header}.${payload}`)
    .digest("base64url");
  return `${header}.${payload}.${sig}`;
}

function verifyAccessTokenSignature(token: string): SignedTokenClaims | null {
  const parts = token.split(".");
  if (parts.length !== 3) return null;
  const [header, payload, sig] = parts;
  const expected = createHmac("sha256", getSigningSecret())
    .update(`${header}.${payload}`)
    .digest("base64url");

  const sigBuf = Buffer.from(sig);
  const expBuf = Buffer.from(expected);
  if (sigBuf.length !== expBuf.length || !timingSafeEqual(sigBuf, expBuf)) {
    return null;
  }

  try {
    const parsed = JSON.parse(Buffer.from(payload, "base64url").toString("utf8")) as SignedTokenClaims;
    const nowSec = Math.floor(Date.now() / 1000);
    if (
      !parsed.sub ||
      !parsed.email ||
      !parsed.fam ||
      typeof parsed.exp !== "number" ||
      typeof parsed.absExp !== "number" ||
      nowSec >= parsed.exp ||
      nowSec >= parsed.absExp
    ) {
      return null;
    }
    return parsed;
  } catch {
    return null;
  }
}

export function extractBearerToken(request: Request): string | null {
  const authHeader = request.headers.get("authorization") || "";
  if (!authHeader.toLowerCase().startsWith("bearer ")) return null;
  const token = authHeader.slice(7).trim();
  if (!token || token.length > 4096) return null;
  return token;
}

export interface MobileAdminSession {
  userId: string;
  email: string;
  sessionFamilyId: string;
  accessTokenHash: string;
  createdAt: string;
  expiresAt: string;
  absoluteExpiresAt: string;
  deviceLabel: string | null;
}

export async function checkMobileLoginRateLimit(
  ip: string,
  email: string
): Promise<boolean> {
  if (!isSupabaseConfigured()) {
    const res = checkRateLimit(ip, "mobile-admin-login", 8, 60, email, 8);
    return res.allowed;
  }

  const buckets = [`mobile:ip:${ip || "unknown"}`];
  if (email) buckets.push(`mobile:email:${email.trim().toLowerCase()}`);

  try {
    for (const bucket of buckets) {
      const { data, error } = await getSupabaseAdmin().rpc("check_admin_auth_rate_limit", {
        p_bucket_key: sha256Hex(bucket),
        p_limit: 8,
        p_window_seconds: 60,
      });
      if (error) throw error;
      if (data !== true) return false;
    }
    return true;
  } catch {
    const res = checkRateLimit(ip, "mobile-admin-login", 8, 60, email, 8);
    return res.allowed;
  }
}

export interface MobileTokenPair {
  accessToken: string;
  refreshToken: string;
  tokenType: "Bearer";
  expiresInSeconds: number;
  idleTimeoutSeconds: number;
  absoluteExpiresAt: string;
  admin: {
    userId: string;
    email: string;
  };
}

export async function signInMobileAdmin(
  email: string,
  password: string,
  deviceLabel?: string
): Promise<MobileTokenPair | null> {
  const supabaseAuth = createSupabaseAuthClient();
  const { data, error } = await supabaseAuth.auth.signInWithPassword({ email, password });

  if (error) {
    if (error.status === 400 || error.status === 401) return null;
    throw new Error("Authentication service error.");
  }

  if (
    !data.user?.email_confirmed_at ||
    !isAllowedMobileAdminEmail(data.user.email)
  ) {
    return null;
  }

  const normalizedEmail = data.user.email.trim().toLowerCase();
  const now = new Date();
  const nowSec = Math.floor(now.getTime() / 1000);
  const absExpSec = nowSec + MOBILE_ABSOLUTE_TIMEOUT_SECONDS;
  const accessExpSec = Math.min(nowSec + MOBILE_ACCESS_TTL_SECONDS, absExpSec);
  const sessionFamilyId = randomUUID();
  const refreshToken = randomBytes(32).toString("hex");

  const accessToken = signAccessToken({
    sub: data.user.id,
    email: normalizedEmail,
    fam: sessionFamilyId,
    jti: randomUUID(),
    iat: nowSec,
    exp: accessExpSec,
    absExp: absExpSec,
  });

  const cleanDevice =
    typeof deviceLabel === "string" && deviceLabel.trim()
      ? deviceLabel.trim().slice(0, 120)
      : "Android Admin";

  const { error: insertError } = await getSupabaseAdmin()
    .from("portal_admin_sessions")
    .insert({
      access_token_hash: sha256Hex(accessToken),
      refresh_token_hash: sha256Hex(refreshToken),
      session_family_id: sessionFamilyId,
      client_type: "android",
      device_label: cleanDevice,
      auth_user_id: data.user.id,
      email: normalizedEmail,
      created_at: now.toISOString(),
      last_activity_at: now.toISOString(),
      expires_at: new Date(absExpSec * 1000).toISOString(),
    });

  if (insertError) {
    throw new Error("Could not initialize mobile admin session.");
  }

  await getSupabaseAdmin().from("portal_admin_audit_events").insert({
    actor_user_id: data.user.id,
    actor_email: normalizedEmail,
    action: "mobile.auth.login",
    resource_type: "mobile_session",
    resource_id: sessionFamilyId,
  });

  return {
    accessToken,
    refreshToken,
    tokenType: "Bearer",
    expiresInSeconds: accessExpSec - nowSec,
    idleTimeoutSeconds: MOBILE_IDLE_TIMEOUT_SECONDS,
    absoluteExpiresAt: new Date(absExpSec * 1000).toISOString(),
    admin: {
      userId: data.user.id,
      email: normalizedEmail,
    },
  };
}

export async function refreshMobileAdminSession(
  refreshToken: string,
  deviceLabel?: string
): Promise<{ status: "ok"; tokens: MobileTokenPair } | { status: "expired" | "invalid" }> {
  if (!refreshToken || refreshToken.length > 512) {
    return { status: "invalid" };
  }

  const supabase = getSupabaseAdmin();
  const refreshHash = sha256Hex(refreshToken);

  const { data: existing, error } = await supabase
    .from("portal_admin_sessions")
    .select(
      "access_token_hash,auth_user_id,email,created_at,last_activity_at,expires_at,revoked_at,rotated_at,session_family_id,device_label,client_type"
    )
    .eq("refresh_token_hash", refreshHash)
    .eq("client_type", "android")
    .maybeSingle();

  if (error) {
    throw new Error("Could not verify refresh token.");
  }
  if (!existing) {
    return { status: "invalid" };
  }

  // Reuse detection: if already rotated or revoked, revoke the whole family immediately
  if (existing.revoked_at || existing.rotated_at) {
    if (existing.session_family_id) {
      await supabase
        .from("portal_admin_sessions")
        .update({ revoked_at: new Date().toISOString() })
        .eq("session_family_id", existing.session_family_id)
        .is("revoked_at", null);
    }
    return { status: "expired" };
  }

  const now = new Date();
  const nowMs = now.getTime();
  const createdMs = Date.parse(existing.created_at);
  const lastActivityMs = Date.parse(existing.last_activity_at);
  const expiresMs = Date.parse(existing.expires_at);

  if (
    !isAllowedMobileAdminEmail(existing.email) ||
    nowMs >= expiresMs ||
    nowMs - createdMs >= MOBILE_ABSOLUTE_TIMEOUT_SECONDS * 1000 ||
    nowMs - lastActivityMs >= MOBILE_IDLE_TIMEOUT_SECONDS * 1000
  ) {
    await supabase
      .from("portal_admin_sessions")
      .update({ revoked_at: now.toISOString() })
      .eq("access_token_hash", existing.access_token_hash)
      .is("revoked_at", null);
    return { status: "expired" };
  }

  const nowSec = Math.floor(nowMs / 1000);
  const absExpSec = Math.floor(createdMs / 1000) + MOBILE_ABSOLUTE_TIMEOUT_SECONDS;
  const accessExpSec = Math.min(nowSec + MOBILE_ACCESS_TTL_SECONDS, absExpSec);
  if (accessExpSec <= nowSec) {
    return { status: "expired" };
  }

  const familyId = existing.session_family_id || randomUUID();
  const nextRefreshToken = randomBytes(32).toString("hex");
  const normalizedEmail = String(existing.email).trim().toLowerCase();
  const nextAccessToken = signAccessToken({
    sub: existing.auth_user_id,
    email: normalizedEmail,
    fam: familyId,
    jti: randomUUID(),
    iat: nowSec,
    exp: accessExpSec,
    absExp: absExpSec,
  });

  // Rotate old row atomically (only if still unrevoked/unrotated)
  const { data: rotatedRow, error: rotateError } = await supabase
    .from("portal_admin_sessions")
    .update({
      rotated_at: now.toISOString(),
      revoked_at: now.toISOString(),
    })
    .eq("access_token_hash", existing.access_token_hash)
    .is("revoked_at", null)
    .is("rotated_at", null)
    .select("access_token_hash")
    .maybeSingle();

  if (rotateError || !rotatedRow) {
    return { status: "expired" };
  }

  const cleanDevice =
    typeof deviceLabel === "string" && deviceLabel.trim()
      ? deviceLabel.trim().slice(0, 120)
      : existing.device_label || "Android Admin";

  const { error: insertError } = await supabase.from("portal_admin_sessions").insert({
    access_token_hash: sha256Hex(nextAccessToken),
    refresh_token_hash: sha256Hex(nextRefreshToken),
    session_family_id: familyId,
    client_type: "android",
    device_label: cleanDevice,
    auth_user_id: existing.auth_user_id,
    email: normalizedEmail,
    created_at: existing.created_at, // Preserve original login time for absolute 8h cap
    last_activity_at: now.toISOString(),
    expires_at: new Date(absExpSec * 1000).toISOString(),
  });

  if (insertError) {
    throw new Error("Could not rotate mobile session.");
  }

  await supabase.from("portal_admin_audit_events").insert({
    actor_user_id: existing.auth_user_id,
    actor_email: normalizedEmail,
    action: "mobile.auth.refresh",
    resource_type: "mobile_session",
    resource_id: familyId,
  });

  return {
    status: "ok",
    tokens: {
      accessToken: nextAccessToken,
      refreshToken: nextRefreshToken,
      tokenType: "Bearer",
      expiresInSeconds: accessExpSec - nowSec,
      idleTimeoutSeconds: MOBILE_IDLE_TIMEOUT_SECONDS,
      absoluteExpiresAt: new Date(absExpSec * 1000).toISOString(),
      admin: {
        userId: existing.auth_user_id,
        email: normalizedEmail,
      },
    },
  };
}

export async function verifyMobileBearerSession(
  request: Request
): Promise<
  | { ok: true; session: MobileAdminSession }
  | { ok: false; response: NextResponse }
> {
  const token = extractBearerToken(request);
  if (!token) {
    return {
      ok: false,
      response: mobileError("UNAUTHORIZED", "Bearer access token is required.", 401),
    };
  }

  const claims = verifyAccessTokenSignature(token);
  if (!claims) {
    return {
      ok: false,
      response: mobileError("SESSION_EXPIRED", "Access token is invalid or expired.", 401),
    };
  }

  try {
    if (!isAllowedMobileAdminEmail(claims.email)) {
      return {
        ok: false,
        response: mobileError("FORBIDDEN", "Administrator access is not permitted.", 403),
      };
    }

    const now = new Date();
    const tokenHash = sha256Hex(token);
    const { data: activeRow, error } = await getSupabaseAdmin()
      .from("portal_admin_sessions")
      .update({ last_activity_at: now.toISOString() })
      .eq("access_token_hash", tokenHash)
      .eq("client_type", "android")
      .is("revoked_at", null)
      .gt("expires_at", now.toISOString())
      .gt(
        "last_activity_at",
        new Date(now.getTime() - MOBILE_IDLE_TIMEOUT_SECONDS * 1000).toISOString()
      )
      .gt(
        "created_at",
        new Date(now.getTime() - MOBILE_ABSOLUTE_TIMEOUT_SECONDS * 1000).toISOString()
      )
      .select("access_token_hash,auth_user_id,email,created_at,expires_at,session_family_id,device_label")
      .maybeSingle();

    if (error) {
      return {
        ok: false,
        response: mobileError(
          "SERVICE_UNAVAILABLE",
          "Could not verify administrator session.",
          503
        ),
      };
    }

    if (!activeRow) {
      return {
        ok: false,
        response: mobileError(
          "SESSION_EXPIRED",
          "Session expired or revoked. Please sign in again.",
          401
        ),
      };
    }

    const absoluteExpiresAt = new Date(
      Date.parse(activeRow.created_at) + MOBILE_ABSOLUTE_TIMEOUT_SECONDS * 1000
    ).toISOString();

    return {
      ok: true,
      session: {
        userId: activeRow.auth_user_id,
        email: activeRow.email,
        sessionFamilyId: activeRow.session_family_id || claims.fam,
        accessTokenHash: activeRow.access_token_hash,
        createdAt: activeRow.created_at,
        expiresAt: new Date(claims.exp * 1000).toISOString(),
        absoluteExpiresAt,
        deviceLabel: activeRow.device_label || null,
      },
    };
  } catch {
    return {
      ok: false,
      response: mobileError(
        "SERVICE_UNAVAILABLE",
        "Authentication service is temporarily unavailable.",
        503
      ),
    };
  }
}

export async function revokeMobileSession(
  session: MobileAdminSession,
  allDevices = false
): Promise<void> {
  const supabase = getSupabaseAdmin();
  const nowIso = new Date().toISOString();

  if (allDevices) {
    await supabase
      .from("portal_admin_sessions")
      .update({ revoked_at: nowIso })
      .eq("auth_user_id", session.userId)
      .is("revoked_at", null);
  } else {
    await supabase
      .from("portal_admin_sessions")
      .update({ revoked_at: nowIso })
      .eq("access_token_hash", session.accessTokenHash)
      .is("revoked_at", null);
  }

  await supabase.from("portal_admin_audit_events").insert({
    actor_user_id: session.userId,
    actor_email: session.email,
    action: allDevices ? "mobile.auth.logout_all" : "mobile.auth.logout",
    resource_type: "mobile_session",
    resource_id: session.sessionFamilyId,
  });
}

export async function recordMobileAuditEvent(
  session: MobileAdminSession,
  action: string,
  resourceType?: string,
  resourceId?: string
): Promise<void> {
  if (!isSupabaseConfigured()) return;
  const { error } = await getSupabaseAdmin().from("portal_admin_audit_events").insert({
    actor_user_id: session.userId,
    actor_email: session.email,
    action,
    resource_type: resourceType || null,
    resource_id: resourceId || null,
  });
  if (error) {
    throw new Error("Could not record audit event.");
  }
}

export async function checkIdempotency(
  session: MobileAdminSession,
  endpoint: string,
  idempotencyKey: string | null,
  rawBody: string
): Promise<
  | { hit: false; key: string | null; requestHash: string }
  | { hit: true; statusCode: number; responseBody: unknown }
  | { conflict: true }
> {
  const requestHash = sha256Hex(rawBody);
  if (!idempotencyKey) return { hit: false, key: null, requestHash };

  const cleanKey = idempotencyKey.trim();
  if (!cleanKey || cleanKey.length > 128) {
    return { hit: false, key: null, requestHash };
  }

  const { data, error } = await getSupabaseAdmin()
    .from("portal_mobile_idempotency")
    .select("request_hash,status_code,response_body")
    .eq("actor_user_id", session.userId)
    .eq("endpoint", endpoint)
    .eq("idempotency_key", cleanKey)
    .maybeSingle();

  if (error || !data) {
    return { hit: false, key: cleanKey, requestHash };
  }

  if (data.request_hash !== requestHash) {
    return { conflict: true };
  }

  return {
    hit: true,
    statusCode: data.status_code,
    responseBody: data.response_body,
  };
}

export async function storeIdempotencyResult(
  session: MobileAdminSession,
  endpoint: string,
  key: string | null,
  requestHash: string,
  statusCode: number,
  responseBody: unknown
): Promise<void> {
  if (!key) return;
  await getSupabaseAdmin()
    .from("portal_mobile_idempotency")
    .upsert(
      {
        idempotency_key: key,
        actor_user_id: session.userId,
        endpoint,
        request_hash: requestHash,
        status_code: statusCode,
        response_body: responseBody,
      },
      { onConflict: "actor_user_id,endpoint,idempotency_key" }
    );
}
