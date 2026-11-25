export type AdminNotificationCategory = "article" | "gala" | "contact";

export type AdminNotificationPriority = "urgent" | "high" | "normal";

export type AdminNotificationTargetTab = "blog" | "records";

export type AdminNotificationTargetGroup = "gala" | "contacts";

export interface AdminNotificationItem {
  id: string;
  recordId: string;
  recordType: AdminNotificationCategory;
  category: AdminNotificationCategory;
  priority: AdminNotificationPriority;
  title: string;
  subtitle: string;
  status: string;
  createdAt: string;
  read: boolean;
  targetTab: AdminNotificationTargetTab;
  targetGroup?: AdminNotificationTargetGroup;
}

export type AdminNotificationStreamEvent =
  | {
      type: "init";
      notifications: AdminNotificationItem[];
      unreadCount: number;
      urgentCount: number;
      serverTime: string;
    }
  | {
      type: "upsert";
      notification: AdminNotificationItem;
      serverTime: string;
    }
  | {
      type: "resolved";
      id: string;
      recordId: string;
      category: AdminNotificationCategory;
      serverTime: string;
    }
  | {
      type: "read_state";
      ids: string[] | "all";
      serverTime: string;
    };

export const NOTIFIABLE_RECORD_TYPES: ReadonlySet<string> = new Set([
  "article",
  "gala",
  "contact",
]);

const URGENT_CONTACT_TEXT_PATTERN =
  /\b(urgent|asap|immediately|emergency|critical|escalat(?:e|ion)|time[- ]sensitive|complaint|safety|harassment|incident|refund|payment\s+(?:issue|failed|error)|cannot\s+(?:register|pay|access|login|check\s*in))\b/i;

const URGENT_CONTACT_CATEGORY_PATTERN =
  /(urgent|emergency|complaint|incident|safety|escalation)/i;

const RESOLVED_CONTACT_STATUSES = new Set([
  "resolved",
  "archived",
  "closed",
]);

const RESOLVED_GALA_PAYMENT_STATUSES = new Set([
  "verified",
  "rejected",
  "paid",
  "cancelled",
]);

function readText(value: unknown, maxLen = 140): string {
  if (typeof value !== "string") return "";
  const trimmed = value.replace(/\s+/g, " ").trim();
  if (trimmed.length <= maxLen) return trimmed;
  return `${trimmed.slice(0, maxLen - 1).trimEnd()}…`;
}

function formatAttendeeType(raw: string): string {
  switch (raw) {
    case "dekut_student":
      return "DeKUT Student";
    case "alumni":
      return "Alumni";
    case "staff":
      return "Staff";
    default:
      return raw || "Guest";
  }
}

export function buildNotificationId(
  category: AdminNotificationCategory,
  recordId: string
): string {
  return `${category}:${recordId}`;
}

export function isUrgentContactRecord(data: Record<string, unknown>): boolean {
  const status = readText(data.status, 80).toLowerCase();
  if (RESOLVED_CONTACT_STATUSES.has(status)) return false;

  const priority = readText(data.priority, 40).toLowerCase();
  if (priority === "urgent" || priority === "high") return true;

  const category = readText(data.category, 100);
  const subject = readText(data.subject, 160);
  const message = readText(data.message, 1000);

  if (URGENT_CONTACT_CATEGORY_PATTERN.test(category)) return true;
  if (URGENT_CONTACT_TEXT_PATTERN.test(subject)) return true;
  if (URGENT_CONTACT_TEXT_PATTERN.test(message)) return true;

  return false;
}

export function classifyPortalRecordToNotification(params: {
  id: string;
  recordType: string;
  data: Record<string, unknown>;
  createdAt?: string;
  trashedAt?: string | null;
  read?: boolean;
}): AdminNotificationItem | null {
  const { id, recordType, data, createdAt, trashedAt, read = false } = params;

  if (!id || trashedAt) return null;
  if (!NOTIFIABLE_RECORD_TYPES.has(recordType)) return null;

  const timestamp =
    typeof createdAt === "string" && createdAt
      ? createdAt
      : new Date().toISOString();

  if (recordType === "article") {
    const status = readText(data.status, 60);
    if (status !== "Pending Review") return null;

    const title = readText(data.title, 90) || "Untitled submission";
    const author = readText(data.author, 60) || "Student author";
    const department = readText(data.department, 60);

    return {
      id: buildNotificationId("article", id),
      recordId: id,
      recordType: "article",
      category: "article",
      priority: "high",
      title: "New article submission",
      subtitle: department
        ? `${title} — ${author} (${department})`
        : `${title} — ${author}`,
      status,
      createdAt: timestamp,
      read,
      targetTab: "blog",
    };
  }

  if (recordType === "gala") {
    const paymentStatus = readText(data.paymentStatus, 60) || "Unpaid";
    if (RESOLVED_GALA_PAYMENT_STATUSES.has(paymentStatus.toLowerCase())) {
      return null;
    }
    if (
      paymentStatus !== "Unpaid" &&
      paymentStatus !== "Pending verification"
    ) {
      return null;
    }

    const name = readText(data.name, 70) || "Guest attendee";
    const attendeeType = formatAttendeeType(readText(data.attendeeType, 40));
    const mpesaRef = readText(data.mpesaRef, 30);
    const ticketPriceKsh =
      typeof data.ticketPriceKsh === "number" && data.ticketPriceKsh > 0
        ? `Ksh ${data.ticketPriceKsh.toLocaleString("en-KE")}`
        : "";

    const parts = [name, attendeeType];
    if (ticketPriceKsh) parts.push(ticketPriceKsh);
    if (mpesaRef) parts.push(`M-Pesa ${mpesaRef}`);

    const isAwaitingVerification = paymentStatus === "Pending verification";
    return {
      id: buildNotificationId("gala", id),
      recordId: id,
      recordType: "gala",
      category: "gala",
      priority: isAwaitingVerification ? "high" : "normal",
      title: isAwaitingVerification
        ? "Gala payment awaiting verification"
        : "Pending gala registration",
      subtitle: parts.join(" · "),
      status: paymentStatus,
      createdAt: timestamp,
      read,
      targetTab: "records",
      targetGroup: "gala",
    };
  }

  if (recordType === "contact") {
    if (!isUrgentContactRecord(data)) return null;

    const status = readText(data.status, 60) || "New / Unread";
    const subject = readText(data.subject, 90) || "Urgent message";
    const sender = readText(data.name, 60) || "Portal visitor";
    const ticketId = readText(data.ticketId, 32);

    return {
      id: buildNotificationId("contact", id),
      recordId: id,
      recordType: "contact",
      category: "contact",
      priority: "urgent",
      title: "Urgent contact inquiry",
      subtitle: ticketId
        ? `${subject} — ${sender} (${ticketId})`
        : `${subject} — ${sender}`,
      status,
      createdAt: timestamp,
      read,
      targetTab: "records",
      targetGroup: "contacts",
    };
  }

  return null;
}

const PRIORITY_RANK: Record<AdminNotificationPriority, number> = {
  urgent: 0,
  high: 1,
  normal: 2,
};

export function sortAdminNotifications(
  items: AdminNotificationItem[]
): AdminNotificationItem[] {
  return [...items].sort((a, b) => {
    if (a.read !== b.read) return a.read ? 1 : -1;
    const priorityDiff = PRIORITY_RANK[a.priority] - PRIORITY_RANK[b.priority];
    if (priorityDiff !== 0) return priorityDiff;
    return b.createdAt.localeCompare(a.createdAt);
  });
}

export function summarizeNotifications(items: AdminNotificationItem[]): {
  unreadCount: number;
  urgentCount: number;
} {
  let unreadCount = 0;
  let urgentCount = 0;
  for (const item of items) {
    if (!item.read) {
      unreadCount += 1;
      if (item.priority === "urgent") {
        urgentCount += 1;
      }
    }
  }
  return { unreadCount, urgentCount };
}
