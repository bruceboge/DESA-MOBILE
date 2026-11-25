import { getClientIp } from "@/lib/antiSpam";
import {
  checkMobileLoginRateLimit,
  signInMobileAdmin,
} from "@/lib/mobileAuth";
import { mobileError, mobileOk } from "@/lib/mobileResponses";

export const dynamic = "force-dynamic";

export async function POST(request: Request) {
  try {
    const contentLength = Number(request.headers.get("content-length") || 0);
    if (contentLength > 16 * 1024) {
      return mobileError("PAYLOAD_TOO_LARGE", "Sign-in request is too large.", 413);
    }

    const body = (await request.json().catch(() => null)) as
      | { email?: unknown; password?: unknown; deviceLabel?: unknown }
      | null;

    const email = typeof body?.email === "string" ? body.email.trim().toLowerCase() : "";
    const password = typeof body?.password === "string" ? body.password : "";
    const deviceLabel = typeof body?.deviceLabel === "string" ? body.deviceLabel : undefined;

    if (!(await checkMobileLoginRateLimit(getClientIp(request), email))) {
      return mobileError(
        "RATE_LIMITED",
        "Too many sign-in attempts. Please wait 60 seconds.",
        429,
        { "Retry-After": "60" }
      );
    }

    if (!email || email.length > 254 || !password || password.length > 1024) {
      return mobileError("UNAUTHORIZED", "Invalid administrator credentials.", 401);
    }

    const tokens = await signInMobileAdmin(email, password, deviceLabel);
    if (!tokens) {
      return mobileError("UNAUTHORIZED", "Invalid administrator credentials.", 401);
    }

    return mobileOk(tokens, 200);
  } catch {
    return mobileError(
      "SERVICE_UNAVAILABLE",
      "Administrator sign-in service is temporarily unavailable.",
      503
    );
  }
}
