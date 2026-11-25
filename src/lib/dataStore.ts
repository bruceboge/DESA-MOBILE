import "server-only";
import { randomUUID } from "crypto";
import fs from "fs";
import path from "path";
import { getSupabaseAdmin, isSupabaseConfigured } from "@/lib/supabaseAdmin";
import { getNairobiDate } from "@/lib/antiSpam";
import { publishNotificationForRecord } from "@/lib/adminNotificationBus";

export interface BlogArticle {
  id: string;
  title: string;
  author: string;
  regNumber: string;
  department: string;
  category: string;
  date: string;
  summary: string;
  content: string;
  highlights: string[];
  imageUrl?: string;
  externalLink?: string;
  status: "Published" | "Pending Review";
}

export interface GalleryPhoto {
  id: string;
  title: string;
  category: string;
  department: string;
  location: string;
  date: string;
  description: string;
  image: string;
}

export interface NewsEventItem {
  id: string;
  slug: string;
  title: string;
  type: "event" | "news";
  eventDate?: string;
  date: string;
  location?: string;
  coverImage?: string;
  excerpt: string;
  content: string;
  recapPhotos?: string[];
  isPast?: boolean;
}

export type PortalRecordType =
  | "article"
  | "gallery"
  | "news"
  | "membership"
  | "registration"
  | "contact"
  | "gala"
  | "roll_call"
  | "meeting";

interface PortalRecordRow {
  id: string;
  data: Record<string, unknown>;
}

export interface AdminPortalRecord {
  id: string;
  recordType: PortalRecordType;
  data: Record<string, unknown>;
  createdAt: string;
  trashedAt?: string;
}

export interface AdminPortalStats {
  members: number;
  contacts: number;
  gala: number;
  attendance: number;
  meetings: number;
  articles: number;
  pendingArticles: number;
  news: number;
  gallery: number;
  total: number;
}

export interface AdminDashboardOverview {
  stats: AdminPortalStats;
  upcomingMeetings: Array<{
    id: string;
    title: string;
    sessionDate: string;
    location: string;
    status: string;
  }>;
  recentActivity: Array<{
    id: number;
    actorEmail: string;
    action: string;
    resourceType: string;
    resourceId: string;
    createdAt: string;
  }>;
  sheetsSync: {
    queued: number;
    processing: number;
    failed: number;
    recentFailures: Array<{
      recordType: string;
      attempts: number;
      lastError: string;
      createdAt: string;
    }>;
  };
}

// ---------------------------------------------------------------------------
// In-memory fallback store (used when Supabase is unconfigured or unreachable)
// Seeded from committed content/data/*.json files.
// ---------------------------------------------------------------------------
interface MemoryRecord {
  id: string;
  recordType: PortalRecordType;
  data: Record<string, unknown>;
  createdAt: string;
  trashedAt?: string;
}

let memoryStoreInitialized = false;
let supabaseOffline = false;
const memoryRecords = new Map<string, MemoryRecord>();
const memoryRefCounters = new Map<string, number>();

function readSeedJson<T>(relativePath: string): T[] {
  try {
    const filePath = path.join(process.cwd(), relativePath);
    if (!fs.existsSync(filePath)) return [];
    const raw = fs.readFileSync(filePath, "utf8");
    const parsed: unknown = JSON.parse(raw);
    return Array.isArray(parsed) ? (parsed as T[]) : [];
  } catch {
    return [];
  }
}

function ensureMemoryStore(): void {
  if (memoryStoreInitialized) return;
  memoryStoreInitialized = true;

  const articles = readSeedJson<Record<string, unknown>>("content/data/articles.json");
  for (const article of articles) {
    const id = typeof article.id === "string" && article.id ? article.id : `art-${randomUUID()}`;
    memoryRecords.set(id, {
      id,
      recordType: "article",
      data: { ...article, id },
      createdAt: new Date().toISOString(),
    });
  }

  const gallery = readSeedJson<Record<string, unknown>>("content/data/gallery.json");
  for (const photo of gallery) {
    const id = typeof photo.id === "string" && photo.id ? photo.id : `gal-${randomUUID()}`;
    memoryRecords.set(id, {
      id,
      recordType: "gallery",
      data: { ...photo, id },
      createdAt: new Date().toISOString(),
    });
  }

  const news = readSeedJson<Record<string, unknown>>("content/data/news.json");
  for (const item of news) {
    const id = typeof item.id === "string" && item.id ? item.id : `news-${randomUUID()}`;
    memoryRecords.set(id, {
      id,
      recordType: "news",
      data: { ...item, id },
      createdAt: new Date().toISOString(),
    });
  }
}

function isSupabaseUnavailableError(err: unknown): boolean {
  const msg = (err instanceof Error ? err.message : String(err)).toLowerCase();
  return (
    msg.includes("supabase is not configured") ||
    msg.includes("fetch failed") ||
    msg.includes("enotfound") ||
    msg.includes("econnrefused") ||
    msg.includes("etimedout") ||
    msg.includes("eai_again") ||
    msg.includes("network")
  );
}

async function withSupabaseFallback<T>(
  supabaseFn: () => Promise<T>,
  memoryFn: () => T | Promise<T>
): Promise<T> {
  if (!isSupabaseConfigured() || supabaseOffline) {
    ensureMemoryStore();
    return await memoryFn();
  }
  try {
    return await supabaseFn();
  } catch (err) {
    if (isSupabaseUnavailableError(err)) {
      if (!supabaseOffline) {
        supabaseOffline = true;
        console.warn("[AI Studio] Supabase unreachable — using seeded in-memory store");
      }
      ensureMemoryStore();
      return await memoryFn();
    }
    throw err;
  }
}

export async function nextPortalReference(
  type: "contact" | "roll-call"
): Promise<string> {
  const year = new Date().getFullYear();
  const prefix =
    type === "contact" ? `MSG-${year}` : `RC-${year}`;

  return withSupabaseFallback(
    async () => {
      const { data, error } = await getSupabaseAdmin().rpc("next_portal_reference", {
        p_prefix: prefix,
      });
      if (error) throw new Error(`Could not create ${type} reference: ${error.message}`);
      if (typeof data !== "string") {
        throw new Error(`Could not create ${type} reference: Supabase returned an invalid value.`);
      }
      return data;
    },
    () => {
      const next = (memoryRefCounters.get(prefix) || 0) + 1;
      memoryRefCounters.set(prefix, next);
      return `${prefix}-${String(next).padStart(6, "0")}`;
    }
  );
}

async function listRecords<T>(
  recordType: PortalRecordType,
  status?: string
): Promise<T[]> {
  return withSupabaseFallback(
    async () => {
      let query = getSupabaseAdmin()
        .from("portal_records")
        .select("id,data")
        .eq("record_type", recordType)
        .is("trashed_at", null)
        .order("created_at", { ascending: false });
      if (status) query = query.eq("data->>status", status);

      const { data, error } = await query;
      if (error) throw new Error(`Could not load ${recordType} records: ${error.message}`);
      return ((data || []) as PortalRecordRow[]).map((row) => row.data as T);
    },
    () =>
      Array.from(memoryRecords.values())
        .filter((r) => r.recordType === recordType && !r.trashedAt)
        .filter((r) => !status || r.data.status === status)
        .sort((a, b) => b.createdAt.localeCompare(a.createdAt))
        .map((r) => r.data as T)
  );
}

export async function getAdminPortalRecords(
  recordTypes: PortalRecordType[],
  limit: number,
  offset: number,
  search = "",
  includeTrashed = false
): Promise<{ records: AdminPortalRecord[]; total: number }> {
  return withSupabaseFallback(
    async () => {
      let query = getSupabaseAdmin()
        .from("portal_records")
        .select("id,record_type,data,created_at,trashed_at", { count: "exact" })
        .in("record_type", recordTypes);

      query = includeTrashed
        ? query.not("trashed_at", "is", null)
        : query.is("trashed_at", null);

      if (search) {
        const searchableFields = [
          "fullName",
          "name",
          "regNumber",
          "email",
          "phone",
          "memberId",
          "subject",
          "ticketId",
          "title",
          "author",
          "category",
          "department",
          "attendeeType",
          "course",
          "eventDate",
          "sessionDate",
          "sessionTopic",
          "status",
          "slug",
        ];
        const pattern = `"*${search}*"`;
        query = query.or(
          searchableFields.map((field) => `data->>${field}.ilike.${pattern}`).join(",")
        );
      }

      const { data, count, error } = await query
        .order("created_at", { ascending: false })
        .range(offset, offset + limit - 1);

      if (error) throw new Error(`Could not load admin records: ${error.message}`);
      return {
        records: (data || []).map((row) => ({
          id: row.id,
          recordType: row.record_type as PortalRecordType,
          data: row.data as Record<string, unknown>,
          createdAt: row.created_at,
          ...(row.trashed_at ? { trashedAt: row.trashed_at } : {}),
        })),
        total: count || 0,
      };
    },
    () => {
      const needle = search.trim().toLowerCase();
      const filtered = Array.from(memoryRecords.values())
        .filter((r) => recordTypes.includes(r.recordType))
        .filter((r) => (includeTrashed ? Boolean(r.trashedAt) : !r.trashedAt))
        .filter((r) => {
          if (!needle) return true;
          return Object.values(r.data).some(
            (val) => typeof val === "string" && val.toLowerCase().includes(needle)
          );
        })
        .sort((a, b) => b.createdAt.localeCompare(a.createdAt));

      return {
        records: filtered.slice(offset, offset + limit).map((row) => ({
          id: row.id,
          recordType: row.recordType,
          data: row.data,
          createdAt: row.createdAt,
          ...(row.trashedAt ? { trashedAt: row.trashedAt } : {}),
        })),
        total: filtered.length,
      };
    }
  );
}

export async function getAdminTrashRecords(
  limit: number,
  offset: number,
  search = ""
): Promise<{ records: AdminPortalRecord[]; total: number }> {
  return getAdminPortalRecords(
    [
      "membership",
      "registration",
      "contact",
      "gala",
      "roll_call",
      "meeting",
      "article",
      "news",
      "gallery",
    ],
    limit,
    offset,
    search,
    true
  );
}

export async function getAdminPortalStats(): Promise<AdminPortalStats> {
  const recordTypes: PortalRecordType[] = [
    "membership",
    "registration",
    "contact",
    "gala",
    "roll_call",
    "article",
    "news",
    "gallery",
    "meeting",
  ];

  return withSupabaseFallback(
    async () => {
      const [counts, pendingArticles] = await Promise.all([
        Promise.all(
          recordTypes.map(async (recordType) => {
            const { count, error } = await getSupabaseAdmin()
              .from("portal_records")
              .select("id", { count: "exact", head: true })
              .eq("record_type", recordType)
              .is("trashed_at", null);
            if (error) throw new Error(`Could not count ${recordType} records: ${error.message}`);
            return [recordType, count || 0] as const;
          })
        ),
        getSupabaseAdmin()
          .from("portal_records")
          .select("id", { count: "exact", head: true })
          .eq("record_type", "article")
          .eq("data->>status", "Pending Review")
          .is("trashed_at", null),
      ]);
      if (pendingArticles.error) {
        throw new Error(`Could not count pending articles: ${pendingArticles.error.message}`);
      }
      const byType = Object.fromEntries(counts) as Record<PortalRecordType, number>;
      const stats = {
        members: byType.membership + byType.registration,
        contacts: byType.contact,
        gala: byType.gala,
        attendance: byType.roll_call,
        meetings: byType.meeting,
        articles: byType.article,
        pendingArticles: pendingArticles.count || 0,
        news: byType.news,
        gallery: byType.gallery,
      };

      const total = recordTypes.reduce((sum, recordType) => sum + byType[recordType], 0);
      return { ...stats, total };
    },
    () => {
      const active = Array.from(memoryRecords.values()).filter((r) => !r.trashedAt);
      const countType = (type: PortalRecordType) =>
        active.filter((r) => r.recordType === type).length;
      const pendingArticles = active.filter(
        (r) => r.recordType === "article" && r.data.status === "Pending Review"
      ).length;
      return {
        members: countType("membership") + countType("registration"),
        contacts: countType("contact"),
        gala: countType("gala"),
        attendance: countType("roll_call"),
        meetings: countType("meeting"),
        articles: countType("article"),
        pendingArticles,
        news: countType("news"),
        gallery: countType("gallery"),
        total: active.length,
      };
    }
  );
}

export async function getAdminDashboardOverview(): Promise<AdminDashboardOverview> {
  const today = getNairobiDate();

  return withSupabaseFallback(
    async () => {
      const supabase = getSupabaseAdmin();
      const [stats, meetings, activityResult, queuedResult, processingResult, failuresResult] =
        await Promise.all([
          getAdminPortalStats(),
          getAllMeetings(),
          supabase
            .from("portal_admin_audit_events")
            .select("id,actor_email,action,resource_type,resource_id,created_at")
            .order("created_at", { ascending: false })
            .limit(6),
          supabase
            .from("sheet_sync_outbox")
            .select("id", { count: "exact", head: true })
            .eq("status", "pending")
            .eq("attempts", 0),
          supabase
            .from("sheet_sync_outbox")
            .select("id", { count: "exact", head: true })
            .eq("status", "processing"),
          supabase
            .from("sheet_sync_outbox")
            .select("record_type,attempts,last_error,created_at", { count: "exact" })
            .eq("status", "pending")
            .gt("attempts", 0)
            .order("created_at", { ascending: false })
            .limit(3),
        ]);

      if (activityResult.error) throw new Error(`Could not load admin activity: ${activityResult.error.message}`);
      if (queuedResult.error) throw new Error(`Could not load pending sheet syncs: ${queuedResult.error.message}`);
      if (processingResult.error) throw new Error(`Could not load active sheet syncs: ${processingResult.error.message}`);
      if (failuresResult.error) throw new Error(`Could not load failed sheet syncs: ${failuresResult.error.message}`);

      const upcomingMeetings = meetings
        .map((meeting) => ({
          id: meeting.id,
          title: String(meeting.data.title || "Untitled meeting"),
          sessionDate: String(meeting.data.sessionDate || ""),
          location: String(meeting.data.location || ""),
          status: String(meeting.data.status || "Draft"),
        }))
        .filter((meeting) =>
          meeting.sessionDate >= today && meeting.status !== "Closed" && meeting.sessionDate
        )
        .sort((first, second) => first.sessionDate.localeCompare(second.sessionDate))
        .slice(0, 4);

      return {
        stats,
        upcomingMeetings,
        recentActivity: (activityResult.data || []).map((event) => ({
          id: event.id,
          actorEmail: event.actor_email,
          action: event.action,
          resourceType: event.resource_type || "",
          resourceId: event.resource_id || "",
          createdAt: event.created_at,
        })),
        sheetsSync: {
          queued: queuedResult.count || 0,
          processing: processingResult.count || 0,
          failed: failuresResult.count || 0,
          recentFailures: (failuresResult.data || []).map((failure) => ({
            recordType: failure.record_type,
            attempts: failure.attempts,
            lastError: failure.last_error || "Sync attempt failed.",
            createdAt: failure.created_at,
          })),
        },
      };
    },
    async () => {
      const [stats, meetings] = await Promise.all([getAdminPortalStats(), getAllMeetings()]);
      const upcomingMeetings = meetings
        .map((meeting) => ({
          id: meeting.id,
          title: String(meeting.data.title || "Untitled meeting"),
          sessionDate: String(meeting.data.sessionDate || ""),
          location: String(meeting.data.location || ""),
          status: String(meeting.data.status || "Draft"),
        }))
        .filter((meeting) =>
          meeting.sessionDate >= today && meeting.status !== "Closed" && meeting.sessionDate
        )
        .sort((first, second) => first.sessionDate.localeCompare(second.sessionDate))
        .slice(0, 4);

      return {
        stats,
        upcomingMeetings,
        recentActivity: [],
        sheetsSync: { queued: 0, processing: 0, failed: 0, recentFailures: [] },
      };
    }
  );
}

export async function getPortalRecord(
  recordType: PortalRecordType,
  id: string
): Promise<Record<string, unknown> | null> {
  return withSupabaseFallback(
    async () => {
      const { data, error } = await getSupabaseAdmin()
        .from("portal_records")
        .select("data")
        .eq("id", id)
        .eq("record_type", recordType)
        .is("trashed_at", null)
        .maybeSingle();

      if (error) throw new Error(`Could not load ${recordType} record: ${error.message}`);
      return (data?.data as Record<string, unknown> | undefined) || null;
    },
    () => {
      const record = memoryRecords.get(id);
      if (!record || record.recordType !== recordType || record.trashedAt) return null;
      return record.data;
    }
  );
}

export async function savePortalRecord(
  recordType: PortalRecordType,
  id: string,
  data: object
): Promise<void> {
  await withSupabaseFallback(
    async () => {
      const { error } = await getSupabaseAdmin().rpc("save_portal_record", {
        p_record_id: id,
        p_record_type: recordType,
        p_data: data,
      });
      if (error) throw new Error(`Could not save ${recordType} record: ${error.message}`);
    },
    () => {
      const existing = memoryRecords.get(id);
      memoryRecords.set(id, {
        id,
        recordType,
        data: { ...(data as Record<string, unknown>) },
        createdAt: existing?.createdAt || new Date().toISOString(),
        ...(existing?.trashedAt ? { trashedAt: existing.trashedAt } : {}),
      });
    }
  );

  void publishNotificationForRecord({
    recordType,
    id,
    data: data as Record<string, unknown>,
    createdAt: new Date().toISOString(),
    removed: false,
  }).catch(() => {});
}

export async function deletePortalRecord(
  recordType: PortalRecordType,
  id: string
): Promise<boolean> {
  const deleted = await withSupabaseFallback(
    async () => {
      const { data, error } = await getSupabaseAdmin().rpc("trash_portal_record", {
        p_record_id: id,
        p_record_type: recordType,
      });
      if (error) throw new Error(`Could not move ${recordType} record to Trash: ${error.message}`);
      return Boolean(data);
    },
    () => {
      const existing = memoryRecords.get(id);
      if (!existing || existing.recordType !== recordType || existing.trashedAt) return false;
      existing.trashedAt = new Date().toISOString();
      return true;
    }
  );

  if (deleted) {
    void publishNotificationForRecord({
      recordType,
      id,
      removed: true,
    }).catch(() => {});
  }
  return deleted;
}

export async function restorePortalRecord(
  recordType: PortalRecordType,
  id: string
): Promise<boolean> {
  const restored = await withSupabaseFallback(
    async () => {
      const { data, error } = await getSupabaseAdmin().rpc("restore_portal_record", {
        p_record_id: id,
        p_record_type: recordType,
      });
      if (error) throw new Error(`Could not restore ${recordType} record: ${error.message}`);
      return Boolean(data);
    },
    () => {
      const existing = memoryRecords.get(id);
      if (!existing || existing.recordType !== recordType || !existing.trashedAt) return false;
      delete existing.trashedAt;
      return true;
    }
  );

  if (restored) {
    void getPortalRecord(recordType, id)
      .then((restoredData) => {
        if (!restoredData) return;
        return publishNotificationForRecord({
          recordType,
          id,
          data: restoredData,
          removed: false,
        });
      })
      .catch(() => {});
  }
  return restored;
}

export async function permanentlyDeleteTrashedPortalRecord(
  recordType: PortalRecordType,
  id: string
): Promise<boolean> {
  const purged = await withSupabaseFallback(
    async () => {
      if (recordType === "meeting") {
        const { count, error: attendanceError } = await getSupabaseAdmin()
          .from("portal_records")
          .select("id", { count: "exact", head: true })
          .eq("record_type", "roll_call")
          .eq("data->>meetingId", id);
        if (attendanceError) {
          throw new Error(`Could not verify meeting attendance before deletion: ${attendanceError.message}`);
        }
        if (count) {
          throw new Error("Meetings with attendance history cannot be permanently deleted.");
        }
      }

      const { data, error } = await getSupabaseAdmin().rpc("permanently_delete_trashed_record", {
        p_record_id: id,
        p_record_type: recordType,
      });
      if (error) throw new Error(`Could not permanently delete ${recordType} record: ${error.message}`);
      return Boolean(data);
    },
    () => {
      const existing = memoryRecords.get(id);
      if (!existing || existing.recordType !== recordType || !existing.trashedAt) return false;
      return memoryRecords.delete(id);
    }
  );

  if (purged) {
    void publishNotificationForRecord({
      recordType,
      id,
      removed: true,
    }).catch(() => {});
  }
  return purged;
}

export async function getOpenMeetings(sessionDate: string): Promise<AdminPortalRecord[]> {
  return withSupabaseFallback(
    async () => {
      const { data, error } = await getSupabaseAdmin()
        .from("portal_records")
        .select("id,record_type,data,created_at")
        .eq("record_type", "meeting")
        .eq("data->>status", "Open")
        .eq("data->>sessionDate", sessionDate)
        .is("trashed_at", null)
        .order("created_at", { ascending: false });

      if (error) throw new Error(`Could not load open meetings: ${error.message}`);
      return (data || []).map((row) => ({
        id: row.id,
        recordType: "meeting",
        data: row.data as Record<string, unknown>,
        createdAt: row.created_at,
      }));
    },
    () =>
      Array.from(memoryRecords.values())
        .filter(
          (r) =>
            r.recordType === "meeting" &&
            !r.trashedAt &&
            r.data.status === "Open" &&
            r.data.sessionDate === sessionDate
        )
        .sort((a, b) => b.createdAt.localeCompare(a.createdAt))
        .map((row) => ({
          id: row.id,
          recordType: "meeting",
          data: row.data,
          createdAt: row.createdAt,
        }))
  );
}

export async function getAllMeetings(): Promise<AdminPortalRecord[]> {
  return withSupabaseFallback(
    async () => {
      const { data, error } = await getSupabaseAdmin()
        .from("portal_records")
        .select("id,record_type,data,created_at")
        .eq("record_type", "meeting")
        .is("trashed_at", null)
        .order("data->>sessionDate", { ascending: false });

      if (error) throw new Error(`Could not load meetings: ${error.message}`);
      return (data || []).map((row) => ({
        id: row.id,
        recordType: "meeting",
        data: row.data as Record<string, unknown>,
        createdAt: row.created_at,
      }));
    },
    () =>
      Array.from(memoryRecords.values())
        .filter((r) => r.recordType === "meeting" && !r.trashedAt)
        .sort((a, b) => String(b.data.sessionDate || "").localeCompare(String(a.data.sessionDate || "")))
        .map((row) => ({
          id: row.id,
          recordType: "meeting",
          data: row.data,
          createdAt: row.createdAt,
        }))
  );
}

export async function getMeetingAttendees(meetingId: string): Promise<AdminPortalRecord[]> {
  return withSupabaseFallback(
    async () => {
      const { data, error } = await getSupabaseAdmin()
        .from("portal_records")
        .select("id,record_type,data,created_at")
        .eq("record_type", "roll_call")
        .eq("data->>meetingId", meetingId)
        .is("trashed_at", null)
        .order("created_at", { ascending: false });

      if (error) throw new Error(`Could not load meeting attendees: ${error.message}`);
      return (data || []).map((row) => ({
        id: row.id,
        recordType: "roll_call",
        data: row.data as Record<string, unknown>,
        createdAt: row.created_at,
      }));
    },
    () =>
      Array.from(memoryRecords.values())
        .filter(
          (r) =>
            r.recordType === "roll_call" &&
            !r.trashedAt &&
            r.data.meetingId === meetingId
        )
        .sort((a, b) => b.createdAt.localeCompare(a.createdAt))
        .map((row) => ({
          id: row.id,
          recordType: "roll_call",
          data: row.data,
          createdAt: row.createdAt,
        }))
  );
}

export async function addMeeting(meeting: {
  title: string;
  sessionDate: string;
  location?: string;
  description?: string;
  opensAt: string;
  closesAt: string;
  status?: "Open" | "Closed" | "Draft";
}): Promise<AdminPortalRecord> {
  const recordId = `meeting-${randomUUID()}`;
  const meetingData = {
    title: meeting.title,
    sessionDate: meeting.sessionDate,
    location: meeting.location || "DeKUT Main Campus",
    description: meeting.description || "",
    opensAt: meeting.opensAt,
    closesAt: meeting.closesAt,
    status: meeting.status || "Open",
  };
  await savePortalRecord("meeting", recordId, meetingData);
  return {
    id: recordId,
    recordType: "meeting",
    data: meetingData,
    createdAt: new Date().toISOString(),
  };
}

export async function updateMeetingStatus(
  id: string,
  status: "Open" | "Closed" | "Draft"
): Promise<boolean> {
  const existing = await getPortalRecord("meeting", id);
  if (!existing) return false;
  await savePortalRecord("meeting", id, { ...existing, status });
  return true;
}

export async function getOpenMeeting(
  id: string
): Promise<{ title: string; sessionDate: string; opensAt: string; closesAt: string } | null> {
  return withSupabaseFallback(
    async () => {
      const { data, error } = await getSupabaseAdmin()
        .from("portal_records")
        .select("data")
        .eq("id", id)
        .eq("record_type", "meeting")
        .eq("data->>status", "Open")
        .is("trashed_at", null)
        .maybeSingle();

      if (error) throw new Error(`Could not load selected meeting: ${error.message}`);
      if (!data) return null;
      const meeting = data.data as Record<string, unknown>;
      return {
        title: typeof meeting.title === "string" ? meeting.title : "DESA meeting",
        sessionDate: typeof meeting.sessionDate === "string" ? meeting.sessionDate : "",
        // Legacy meetings without a configured window remain available all day.
        opensAt: typeof meeting.opensAt === "string" ? meeting.opensAt : "00:00",
        closesAt: typeof meeting.closesAt === "string" ? meeting.closesAt : "23:59",
      };
    },
    () => {
      const record = memoryRecords.get(id);
      if (!record || record.recordType !== "meeting" || record.trashedAt || record.data.status !== "Open") {
        return null;
      }
      const meeting = record.data;
      return {
        title: typeof meeting.title === "string" ? meeting.title : "DESA meeting",
        sessionDate: typeof meeting.sessionDate === "string" ? meeting.sessionDate : "",
        opensAt: typeof meeting.opensAt === "string" ? meeting.opensAt : "00:00",
        closesAt: typeof meeting.closesAt === "string" ? meeting.closesAt : "23:59",
      };
    }
  );
}

export async function recordMeetingAttendance(
  id: string,
  data: object
): Promise<void> {
  return withSupabaseFallback(
    async () => {
      const { error } = await getSupabaseAdmin().rpc("record_meeting_attendance", {
        p_record_id: id,
        p_data: data,
      });
      if (error) throw new Error(`Could not record attendance: ${error.message}`);
    },
    () => savePortalRecord("roll_call", id, data)
  );
}

export async function findMemberByRegistration(regNumber: string): Promise<Record<string, unknown> | null> {
  return withSupabaseFallback(
    async () => {
      const { data, error } = await getSupabaseAdmin()
        .from("portal_records")
        .select("data")
        .in("record_type", ["membership", "registration"])
        .is("trashed_at", null)
        .eq("data->>regNumber", regNumber)
        .order("created_at", { ascending: false })
        .limit(1)
        .maybeSingle();

      if (error) throw new Error(`Could not look up membership record: ${error.message}`);
      return (data?.data as Record<string, unknown> | undefined) || null;
    },
    () => {
      const match = Array.from(memoryRecords.values())
        .filter(
          (r) =>
            (r.recordType === "membership" || r.recordType === "registration") &&
            !r.trashedAt &&
            r.data.regNumber === regNumber
        )
        .sort((a, b) => b.createdAt.localeCompare(a.createdAt))[0];
      return match ? match.data : null;
    }
  );
}

export async function getAllArticles(): Promise<BlogArticle[]> {
  return listRecords<BlogArticle>("article");
}

export async function getPublishedArticles(): Promise<BlogArticle[]> {
  return listRecords<BlogArticle>("article", "Published");
}

export async function getPendingArticles(): Promise<BlogArticle[]> {
  return (await getAllArticles()).filter((article) => article.status === "Pending Review");
}

export async function submitStudentArticle(
  article: Omit<BlogArticle, "id" | "date" | "status">
): Promise<BlogArticle> {
  const newArticle: BlogArticle = {
    ...article,
    id: `art-${randomUUID()}`,
    date: new Date().toLocaleDateString("en-GB", { month: "short", year: "numeric" }),
    status: "Pending Review",
  };
  await savePortalRecord("article", newArticle.id, newArticle);
  return newArticle;
}

export async function updateArticleStatus(
  id: string,
  newStatus: "Published" | "Pending Review"
): Promise<boolean> {
  const article = (await getAllArticles()).find((item) => item.id === id);
  if (!article) return false;
  await savePortalRecord("article", id, { ...article, status: newStatus });
  return true;
}

export async function deleteArticle(id: string): Promise<boolean> {
  return deletePortalRecord("article", id);
}

export async function getGalleryPhotos(): Promise<GalleryPhoto[]> {
  return listRecords<GalleryPhoto>("gallery");
}

export async function addGalleryPhoto(
  photo: Omit<GalleryPhoto, "id">
): Promise<GalleryPhoto> {
  const newPhoto = { ...photo, id: `gal-${randomUUID()}` };
  await savePortalRecord("gallery", newPhoto.id, newPhoto);
  return newPhoto;
}

export async function deleteGalleryPhoto(id: string): Promise<boolean> {
  return deletePortalRecord("gallery", id);
}

export async function getDynamicNewsEvents(): Promise<NewsEventItem[]> {
  return listRecords<NewsEventItem>("news");
}

export async function addNewsEvent(
  item: Omit<NewsEventItem, "id">
): Promise<NewsEventItem> {
  const id = `news-${randomUUID()}`;
  const slugBase = item.slug.replace(/^-+|-+$/g, "") || "announcement";
  const newItem = { ...item, id, slug: `${slugBase}-${id.slice(-8)}` };
  await savePortalRecord("news", newItem.id, newItem);
  return newItem;
}

export async function deleteNewsEvent(id: string): Promise<boolean> {
  return deletePortalRecord("news", id);
}
