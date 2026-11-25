import { verifyMobileBearerSession } from "@/lib/mobileAuth";
import { getMobileAuditEvents } from "@/lib/mobileDataStore";
import { mobileError, mobileOk } from "@/lib/mobileResponses";
import { isSafeQueryToken } from "@/lib/mobileValidation";

export const dynamic = "force-dynamic";

export async function GET(request: Request) {
  const auth = await verifyMobileBearerSession(request);
  if (!auth.ok) return auth.response;

  try {
    const { searchParams } = new URL(request.url);
    const page = Number(searchParams.get("page") || "0");
    const limit = Math.min(Math.max(Number(searchParams.get("limit") || "30"), 1), 100);
    const actor = (searchParams.get("actor") || "").trim();
    const action = (searchParams.get("action") || "").trim();

    if (
      !Number.isSafeInteger(page) ||
      page < 0 ||
      page > 10000 ||
      !isSafeQueryToken(actor, 100) ||
      !isSafeQueryToken(action, 100)
    ) {
      return mobileError("VALIDATION_FAILED", "Invalid audit log query.", 400);
    }

    const result = await getMobileAuditEvents(limit, page * limit, actor, action);
    return mobileOk({
      events: result.events,
      pagination: {
        page,
        limit,
        total: result.total,
        hasMore: (page + 1) * limit < result.total,
      },
    });
  } catch {
    return mobileError("SERVICE_UNAVAILABLE", "Could not load audit history.", 503);
  }
}
