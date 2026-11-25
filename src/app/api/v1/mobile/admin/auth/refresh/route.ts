import { refreshMobileAdminSession } from "@/lib/mobileAuth";
import { mobileError, mobileOk } from "@/lib/mobileResponses";

export const dynamic = "force-dynamic";

export async function POST(request: Request) {
  try {
    const contentLength = Number(request.headers.get("content-length") || 0);
    if (contentLength > 16 * 1024) {
      return mobileError("PAYLOAD_TOO_LARGE", "Refresh request is too large.", 413);
    }

    const body = (await request.json().catch(() => null)) as
      | { refreshToken?: unknown; deviceLabel?: unknown }
      | null;

    const refreshToken = typeof body?.refreshToken === "string" ? body.refreshToken.trim() : "";
    const deviceLabel = typeof body?.deviceLabel === "string" ? body.deviceLabel : undefined;

    if (!refreshToken) {
      return mobileError("VALIDATION_FAILED", "Refresh token is required.", 400);
    }

    const result = await refreshMobileAdminSession(refreshToken, deviceLabel);
    if (result.status === "invalid") {
      return mobileError("UNAUTHORIZED", "Invalid refresh token.", 401);
    }
    if (result.status === "expired") {
      return mobileError(
        "SESSION_EXPIRED",
        "Session expired or revoked. Please sign in again.",
        401
      );
    }
    if (result.status !== "ok") {
      return mobileError("UNAUTHORIZED", "Invalid refresh token.", 401);
    }

    return mobileOk(result.tokens, 200);
  } catch {
    return mobileError(
      "SERVICE_UNAVAILABLE",
      "Session refresh service is temporarily unavailable.",
      503
    );
  }
}
