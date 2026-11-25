import {
  MOBILE_IDLE_TIMEOUT_SECONDS,
  verifyMobileBearerSession,
} from "@/lib/mobileAuth";
import { mobileOk } from "@/lib/mobileResponses";

export const dynamic = "force-dynamic";

export async function GET(request: Request) {
  const auth = await verifyMobileBearerSession(request);
  if (!auth.ok) return auth.response;

  return mobileOk({
    admin: {
      userId: auth.session.userId,
      email: auth.session.email,
    },
    session: {
      sessionFamilyId: auth.session.sessionFamilyId,
      createdAt: auth.session.createdAt,
      expiresAt: auth.session.expiresAt,
      absoluteExpiresAt: auth.session.absoluteExpiresAt,
      idleTimeoutSeconds: MOBILE_IDLE_TIMEOUT_SECONDS,
      deviceLabel: auth.session.deviceLabel,
    },
  });
}
