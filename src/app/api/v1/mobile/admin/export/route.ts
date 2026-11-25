import { NextResponse } from "next/server";
import { recordMobileAuditEvent, verifyMobileBearerSession } from "@/lib/mobileAuth";
import { queryMobileRecords } from "@/lib/mobileDataStore";
import { escapeCsvCell } from "@/lib/mobileDto";
import { mobileError } from "@/lib/mobileResponses";
import { isRecordGroup, RECORD_GROUPS } from "@/lib/mobileValidation";

export const dynamic = "force-dynamic";

const EXPORT_COLUMNS: Record<string, string[]> = {
  members: [
    "memberId",
    "fullName",
    "regNumber",
    "department",
    "yearOfStudy",
    "membershipStatus",
    "paymentStatus",
    "registrationDate",
  ],
  contacts: ["ticketId", "name", "email", "category", "subject", "status", "date"],
  gala: [
    "name",
    "attendeeType",
    "ticketPackage",
    "regNumber",
    "contact",
    "ticketPriceKsh",
    "paymentStatus",
    "mpesaRef",
    "date",
  ],
  attendance: [
    "id",
    "meetingId",
    "regNumber",
    "fullName",
    "yearOfStudy",
    "sessionDate",
    "sessionTopic",
    "timestamp",
    "verified",
  ],
  meetings: ["title", "sessionDate", "opensAt", "closesAt", "location", "status"],
};

export async function GET(request: Request) {
  const auth = await verifyMobileBearerSession(request);
  if (!auth.ok) return auth.response;

  try {
    const { searchParams } = new URL(request.url);
    const group = searchParams.get("group") || "members";
    const meetingId = (searchParams.get("meetingId") || "").trim();

    if (!isRecordGroup(group) || group === "trash" || !Object.hasOwn(EXPORT_COLUMNS, group)) {
      return mobileError("VALIDATION_FAILED", "Unsupported export group.", 400);
    }

    await recordMobileAuditEvent(
      auth.session,
      "mobile.records.export_csv",
      group,
      meetingId || undefined
    );

    const result = await queryMobileRecords({
      recordTypes: RECORD_GROUPS[group],
      limit: 1000,
      offset: 0,
      sort: "newest",
    });

    const filtered =
      group === "attendance" && meetingId
        ? result.records.filter((r) => r.data.meetingId === meetingId)
        : result.records;

    const cols = EXPORT_COLUMNS[group];
    const header = ["recordId", ...cols, "createdAt"].map(escapeCsvCell).join(",");
    const lines = filtered.map((row) =>
      [row.id, ...cols.map((col) => row.data[col]), row.createdAt]
        .map(escapeCsvCell)
        .join(",")
    );

    const csv = [header, ...lines].join("\r\n");
    return new NextResponse(csv, {
      status: 200,
      headers: {
        "Content-Type": "text/csv; charset=utf-8",
        "Content-Disposition": `attachment; filename="desa-${group}-export.csv"`,
        "Cache-Control": "no-store",
        "X-Content-Type-Options": "nosniff",
      },
    });
  } catch {
    return mobileError("SERVICE_UNAVAILABLE", "Could not export records.", 503);
  }
}
