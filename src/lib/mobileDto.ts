import type { AdminDashboardOverview, PortalRecordType } from "@/lib/dataStore";

export interface MobileAdminRecordDto {
  id: string;
  recordType: PortalRecordType;
  createdAt: string;
  updatedAt: string;
  trashedAt: string | null;
  summaryTitle: string;
  summarySubtitle: string;
  status: string | null;
  fields: Record<string, unknown>;
}

export interface MobileMeetingDto {
  id: string;
  title: string;
  sessionDate: string;
  opensAt: string;
  closesAt: string;
  location: string;
  description: string;
  status: "Draft" | "Open" | "Closed";
  effectiveState: "Draft" | "Open" | "Closed" | "Closed automatically";
  createdAt: string;
  updatedAt: string;
}

export interface MobileOverviewDto {
  stats: AdminDashboardOverview["stats"];
  activeRollCallMeetings: MobileMeetingDto[];
  upcomingMeetings: MobileMeetingDto[];
  recentAttendance: Array<{
    id: string;
    regNumber: string;
    fullName: string;
    yearOfStudy: string;
    sessionDate: string;
    sessionTopic: string;
    timestamp: string;
    verified: boolean;
  }>;
  recentActivity: AdminDashboardOverview["recentActivity"];
  sheetsSync: AdminDashboardOverview["sheetsSync"];
}

export function getNairobiClockTime(): string {
  return new Intl.DateTimeFormat("en-GB", {
    timeZone: "Africa/Nairobi",
    hour: "2-digit",
    minute: "2-digit",
    hourCycle: "h23",
  }).format(new Date());
}

export function computeMeetingEffectiveState(
  status: string,
  sessionDate: string,
  opensAt: string,
  closesAt: string,
  todayNairobi: string,
  timeNairobi: string
): MobileMeetingDto["effectiveState"] {
  if (status === "Draft") return "Draft";
  if (status === "Closed") return "Closed";
  if (sessionDate < todayNairobi) return "Closed automatically";
  if (sessionDate === todayNairobi && timeNairobi >= closesAt) {
    return "Closed automatically";
  }
  if (sessionDate === todayNairobi && timeNairobi >= opensAt && timeNairobi < closesAt) {
    return "Open";
  }
  return "Open";
}

export function toMobileMeetingDto(
  row: { id: string; data: Record<string, unknown>; createdAt: string; updatedAt?: string },
  todayNairobi: string,
  timeNairobi: string
): MobileMeetingDto {
  const rawStatus = String(row.data.status || "Draft");
  const status: "Draft" | "Open" | "Closed" =
    rawStatus === "Open" || rawStatus === "Closed" ? rawStatus : "Draft";
  const sessionDate = String(row.data.sessionDate || "");
  const opensAt = typeof row.data.opensAt === "string" ? row.data.opensAt : "00:00";
  const closesAt = typeof row.data.closesAt === "string" ? row.data.closesAt : "23:59";

  return {
    id: row.id,
    title: String(row.data.title || "Untitled meeting"),
    sessionDate,
    opensAt,
    closesAt,
    location: String(row.data.location || "DeKUT Main Campus"),
    description: String(row.data.description || ""),
    status,
    effectiveState: computeMeetingEffectiveState(
      status,
      sessionDate,
      opensAt,
      closesAt,
      todayNairobi,
      timeNairobi
    ),
    createdAt: row.createdAt,
    updatedAt: row.updatedAt || row.createdAt,
  };
}

export function toMobileRecordDto(row: {
  id: string;
  recordType: PortalRecordType;
  data: Record<string, unknown>;
  createdAt: string;
  updatedAt?: string;
  trashedAt?: string | null;
}): MobileAdminRecordDto {
  const data = row.data || {};
  const str = (key: string) => (typeof data[key] === "string" ? String(data[key]) : "");

  let summaryTitle: string = row.id;
  let summarySubtitle: string = row.recordType;
  let status: string | null = str("status") || null;

  switch (row.recordType) {
    case "membership":
    case "registration":
      summaryTitle = str("fullName") || str("regNumber") || row.id;
      summarySubtitle = [str("regNumber"), str("department"), str("yearOfStudy")]
        .filter(Boolean)
        .join(" • ");
      status = str("membershipStatus") || str("status") || "Active";
      break;
    case "meeting":
      summaryTitle = str("title") || "Meeting";
      summarySubtitle = [str("sessionDate"), str("opensAt") && str("closesAt") ? `${str("opensAt")}-${str("closesAt")} EAT` : "", str("location")]
        .filter(Boolean)
        .join(" • ");
      break;
    case "roll_call":
      summaryTitle = str("fullName") || str("regNumber") || row.id;
      summarySubtitle = [str("regNumber"), str("sessionTopic") || str("sessionDate"), str("timestamp")]
        .filter(Boolean)
        .join(" • ");
      status = data.verified === true ? "Verified Member" : "Guest";
      break;
    case "article":
      summaryTitle = str("title") || "Untitled Article";
      summarySubtitle = [str("author"), str("category")].filter(Boolean).join(" • ");
      break;
    case "news":
      summaryTitle = str("title") || "Announcement";
      summarySubtitle = [str("type").toUpperCase(), str("eventDate") || str("date")]
        .filter(Boolean)
        .join(" • ");
      status = data.isPast === true ? "Concluded" : "Active";
      break;
    case "gallery":
      summaryTitle = str("title") || "Gallery Photo";
      summarySubtitle = [str("category"), str("date")].filter(Boolean).join(" • ");
      break;
    case "contact":
      summaryTitle = str("subject") || str("name") || "Contact Message";
      summarySubtitle = [str("ticketId"), str("name"), str("category")].filter(Boolean).join(" • ");
      break;
    case "gala":
      summaryTitle = str("name") || "Gala Reservation";
      summarySubtitle = [str("attendeeType"), str("ticketPackage"), str("regNumber")]
        .filter(Boolean)
        .join(" • ");
      status = str("paymentStatus") || "Unpaid";
      break;
  }

  return {
    id: row.id,
    recordType: row.recordType,
    createdAt: row.createdAt,
    updatedAt: row.updatedAt || row.createdAt,
    trashedAt: row.trashedAt || null,
    summaryTitle,
    summarySubtitle,
    status,
    fields: data,
  };
}

export function escapeCsvCell(value: unknown): string {
  const raw = value === null || value === undefined ? "" : String(value);
  const formulaSafe = /^[=+\-@\t\r]/.test(raw) ? `'${raw}` : raw;
  return `"${formulaSafe.replace(/"/g, '""')}"`;
}
