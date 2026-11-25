import { getNairobiDate } from "@/lib/antiSpam";
import { addMeeting, getAllMeetings } from "@/lib/dataStore";
import {
  checkIdempotency,
  recordMobileAuditEvent,
  storeIdempotencyResult,
  verifyMobileBearerSession,
} from "@/lib/mobileAuth";
import { getNairobiClockTime, toMobileMeetingDto } from "@/lib/mobileDto";
import { mobileError, mobileOk } from "@/lib/mobileResponses";
import { isValidClockTime, isValidIsoDate } from "@/lib/mobileValidation";

export const dynamic = "force-dynamic";

export async function GET(request: Request) {
  const auth = await verifyMobileBearerSession(request);
  if (!auth.ok) return auth.response;

  try {
    const meetings = await getAllMeetings();
    const todayNairobi = getNairobiDate();
    const timeNairobi = getNairobiClockTime();
    return mobileOk({
      timezone: "Africa/Nairobi",
      nairobiDate: todayNairobi,
      nairobiTime: timeNairobi,
      meetings: meetings.map((m) => toMobileMeetingDto(m, todayNairobi, timeNairobi)),
    });
  } catch {
    return mobileError("SERVICE_UNAVAILABLE", "Could not load meetings.", 503);
  }
}

export async function POST(request: Request) {
  const auth = await verifyMobileBearerSession(request);
  if (!auth.ok) return auth.response;

  try {
    const rawBody = await request.text();
    if (rawBody.length > 32 * 1024) {
      return mobileError("PAYLOAD_TOO_LARGE", "Meeting request is too large.", 413);
    }

    const idem = await checkIdempotency(
      auth.session,
      "POST:/api/v1/mobile/admin/meetings",
      request.headers.get("idempotency-key"),
      rawBody
    );
    if ("conflict" in idem) {
      return mobileError("CONFLICT", "Idempotency-Key reused with different payload.", 409);
    }
    if (idem.hit) {
      return mobileOk(idem.responseBody, idem.statusCode);
    }

    const body = JSON.parse(rawBody || "{}") as Record<string, unknown>;
    const title = typeof body.title === "string" ? body.title.trim() : "";
    const sessionDate = typeof body.sessionDate === "string" ? body.sessionDate.trim() : "";
    const opensAt = body.opensAt;
    const closesAt = body.closesAt;
    const location = typeof body.location === "string" ? body.location.trim() : "";
    const description = typeof body.description === "string" ? body.description.trim() : "";
    const status =
      body.status === "Draft" || body.status === "Closed" || body.status === "Open"
        ? body.status
        : "Open";

    if (!title || title.length > 200) {
      return mobileError("VALIDATION_FAILED", "Meeting title must be 1 to 200 characters.", 400);
    }
    if (!isValidIsoDate(sessionDate) || sessionDate < getNairobiDate()) {
      return mobileError(
        "VALIDATION_FAILED",
        "Meeting date must be today or in the future (Africa/Nairobi).",
        400
      );
    }
    if (!isValidClockTime(opensAt) || !isValidClockTime(closesAt) || closesAt <= opensAt) {
      return mobileError(
        "VALIDATION_FAILED",
        "Closing time must be later than opening time in HH:mm format.",
        400
      );
    }
    if (location.length > 200 || description.length > 2000) {
      return mobileError("VALIDATION_FAILED", "Location or description exceeds allowed length.", 400);
    }

    await recordMobileAuditEvent(auth.session, "mobile.meeting.publish", "meeting");
    const created = await addMeeting({
      title,
      sessionDate,
      location: location || "DeKUT Main Campus",
      description,
      opensAt,
      closesAt,
      status,
    });

    const todayNairobi = getNairobiDate();
    const timeNairobi = getNairobiClockTime();
    const payload = { meeting: toMobileMeetingDto(created, todayNairobi, timeNairobi) };

    await storeIdempotencyResult(
      auth.session,
      "POST:/api/v1/mobile/admin/meetings",
      idem.key,
      idem.requestHash,
      201,
      payload
    );

    return mobileOk(payload, 201);
  } catch {
    return mobileError("INTERNAL_ERROR", "Could not create meeting.", 500);
  }
}
