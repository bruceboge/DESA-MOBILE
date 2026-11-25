import {
  isValidEmail,
  isValidName,
  isValidRegNumber,
  normalizeInputText,
} from "@/lib/antiSpam";
import type { PortalRecordType } from "@/lib/dataStore";

export const RECORD_GROUPS = {
  members: ["membership", "registration"],
  meetings: ["meeting"],
  contacts: ["contact"],
  gala: ["gala"],
  attendance: ["roll_call"],
  articles: ["article"],
  news: ["news"],
  gallery: ["gallery"],
} satisfies Record<string, PortalRecordType[]>;

export type MobileRecordGroup = keyof typeof RECORD_GROUPS | "trash";

const EDITABLE_FIELDS: Record<PortalRecordType, Set<string>> = {
  article: new Set([
    "title", "author", "regNumber", "department", "category", "date", "summary",
    "content", "highlights", "imageUrl", "externalLink", "status",
  ]),
  gallery: new Set([
    "title", "category", "department", "location", "date", "description", "image",
  ]),
  news: new Set([
    "slug", "title", "type", "eventDate", "date", "location", "coverImage",
    "excerpt", "content", "recapPhotos", "isPast",
  ]),
  membership: new Set([
    "fullName", "memberId", "regNumber", "email", "phone", "department", "yearOfStudy",
    "interest", "contribution", "membershipStatus", "paymentStatus", "status",
  ]),
  registration: new Set([
    "fullName", "memberId", "regNumber", "email", "phone", "department", "yearOfStudy",
    "interest", "contribution", "status",
  ]),
  contact: new Set(["name", "email", "category", "subject", "message", "status"]),
  gala: new Set([
    "name", "contact", "course", "regNumber", "yearOfStudy", "attendeeType",
    "paymentPledge", "dietary", "paymentName", "mpesaRef", "paymentStatus",
  ]),
  roll_call: new Set([
    "regNumber", "fullName", "yearOfStudy", "sessionDate",
    "sessionTopic", "verified",
  ]),
  meeting: new Set(["title", "sessionDate", "location", "description", "status", "opensAt", "closesAt"]),
};

const FIELD_MAX_LENGTHS: Record<string, number> = {
  title: 200,
  author: 150,
  regNumber: 50,
  department: 100,
  category: 100,
  date: 40,
  summary: 2000,
  content: 45000,
  imageUrl: 2048,
  externalLink: 2048,
  slug: 250,
  eventDate: 40,
  location: 200,
  coverImage: 2048,
  excerpt: 2000,
  description: 5000,
  image: 2048,
  fullName: 200,
  memberId: 50,
  email: 254,
  phone: 100,
  yearOfStudy: 30,
  interest: 1000,
  contribution: 200,
  membershipStatus: 100,
  paymentStatus: 100,
  status: 100,
  name: 200,
  subject: 120,
  message: 3000,
  contact: 300,
  course: 120,
  attendeeType: 100,
  paymentPledge: 200,
  dietary: 1000,
  paymentName: 100,
  mpesaRef: 100,
  sessionDate: 40,
  opensAt: 5,
  closesAt: 5,
  sessionTopic: 120,
};

const BOOLEAN_FIELDS = new Set(["isPast", "verified"]);
const ARRAY_FIELDS: Record<string, number> = {
  highlights: 300,
  recapPhotos: 2048,
};

export function isValidIsoDate(value: string): boolean {
  const parsed = new Date(`${value}T00:00:00.000Z`);
  return (
    /^\d{4}-\d{2}-\d{2}$/.test(value) &&
    !Number.isNaN(parsed.getTime()) &&
    parsed.toISOString().slice(0, 10) === value
  );
}

export function isValidClockTime(value: unknown): value is string {
  return typeof value === "string" && /^([01]\d|2[0-3]):[0-5]\d$/.test(value);
}

export function isSafeImageReference(value: unknown, allowLocalImage = true): value is string {
  if (typeof value !== "string" || value.length > 2048) return false;
  if (!value) return true;
  if (allowLocalImage && value.startsWith("/images/")) return true;
  try {
    return new URL(value).protocol === "https:";
  } catch {
    return false;
  }
}

export function isSafeQueryToken(value: string, maxLen = 100): boolean {
  return value.length <= maxLen && /^[\p{L}\p{N} @.+/'_-]*$/u.test(value);
}

export function isRecordGroup(value: string | null): value is MobileRecordGroup {
  return value === "trash" || (value !== null && Object.hasOwn(RECORD_GROUPS, value));
}

export function isEditableRecordType(value: unknown): value is PortalRecordType {
  return typeof value === "string" && Object.hasOwn(EDITABLE_FIELDS, value);
}

export function validateMobileRecordUpdates(
  recordType: PortalRecordType,
  value: unknown
): Record<string, unknown> | null {
  if (typeof value !== "object" || value === null || Array.isArray(value)) return null;
  const entries = Object.entries(value as Record<string, unknown>);
  if (entries.length === 0) return null;

  const updates: Record<string, unknown> = {};
  const allowedFields = EDITABLE_FIELDS[recordType];

  for (const [field, fieldValue] of entries) {
    if (!allowedFields.has(field)) return null;

    if (BOOLEAN_FIELDS.has(field)) {
      if (typeof fieldValue !== "boolean") return null;
      updates[field] = fieldValue;
      continue;
    }

    const arrayMax = ARRAY_FIELDS[field];
    if (arrayMax !== undefined) {
      if (
        !Array.isArray(fieldValue) ||
        fieldValue.length > 10 ||
        fieldValue.some((item) => typeof item !== "string" || item.length > arrayMax)
      ) {
        return null;
      }
      const list = fieldValue as string[];
      if (field === "recapPhotos" && list.some((item) => !isSafeImageReference(item, true))) {
        return null;
      }
      updates[field] = list.map(normalizeInputText);
      continue;
    }

    const maxLen = FIELD_MAX_LENGTHS[field];
    if (typeof fieldValue !== "string" || maxLen === undefined || fieldValue.length > maxLen) {
      return null;
    }
    if (recordType === "meeting" && field === "description" && fieldValue.length > 2000) {
      return null;
    }
    if (field === "email" && fieldValue && !isValidEmail(fieldValue).valid) return null;
    if (field === "fullName" && fieldValue && !isValidName(fieldValue).valid) return null;
    if (
      field === "regNumber" &&
      ["membership", "registration", "article", "roll_call"].includes(recordType) &&
      !isValidRegNumber(fieldValue).valid
    ) {
      return null;
    }
    if ((field === "imageUrl" || field === "externalLink") && !isSafeImageReference(fieldValue, false)) {
      return null;
    }
    if ((field === "coverImage" || field === "image") && !isSafeImageReference(fieldValue, true)) {
      return null;
    }
    if (field === "type" && recordType === "news" && fieldValue !== "news" && fieldValue !== "event") {
      return null;
    }
    if (
      field === "status" &&
      recordType === "article" &&
      fieldValue !== "Published" &&
      fieldValue !== "Pending Review"
    ) {
      return null;
    }
    if (
      field === "paymentStatus" &&
      recordType === "gala" &&
      !["Unpaid", "Pending verification", "Verified", "Rejected"].includes(fieldValue)
    ) {
      return null;
    }
    if (
      field === "status" &&
      recordType === "meeting" &&
      fieldValue !== "Draft" &&
      fieldValue !== "Open" &&
      fieldValue !== "Closed"
    ) {
      return null;
    }
    if (field === "sessionDate" && recordType === "meeting" && !isValidIsoDate(fieldValue)) {
      return null;
    }
    if (
      recordType === "meeting" &&
      (field === "opensAt" || field === "closesAt") &&
      !isValidClockTime(fieldValue)
    ) {
      return null;
    }

    updates[field] = normalizeInputText(fieldValue);
  }

  return updates;
}
