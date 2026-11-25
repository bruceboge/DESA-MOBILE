import { revokeMobileSession, verifyMobileBearerSession } from "@/lib/mobileAuth";
import { mobileError, mobileOk } from "@/lib/mobileResponses";

export const dynamic = "force-dynamic";

export async function POST(request: Request) {
  const auth = await verifyMobileBearerSession(request);
  if (!auth.ok) return auth.response;

  try {
    const body = (await request.json().catch(() => ({}))) as { allDevices?: unknown };
    const allDevices = body?.allDevices === true;
    await revokeMobileSession(auth.session, allDevices);
    return mobileOk({ loggedOut: true, allDevices }, 200);
  } catch {
    return mobileError(
      "SERVICE_UNAVAILABLE",
      "Could not revoke administrator session.",
      503
    );
  }
}
