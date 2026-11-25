import "server-only";
import { getSupabaseAdmin, isSupabaseConfigured } from "@/lib/supabaseAdmin";
import {
  getAdminPortalRecords,
  getAdminTrashRecords,
  getPortalRecord,
  type PortalRecordType,
} from "@/lib/dataStore";

export interface PortalRecordWithTimestamps {
  id: string;
  recordType: PortalRecordType;
  data: Record<string, unknown>;
  createdAt: string;
  updatedAt: string;
  trashedAt?: string | null;
}

function isNetworkUnavailable(err: unknown): boolean {
  const msg = (err instanceof Error ? err.message : String(err)).toLowerCase();
  return (
    msg.includes("supabase is not configured") ||
    msg.includes("fetch failed") ||
    msg.includes("enotfound") ||
    msg.includes("econnrefused") ||
    msg.includes("etimedout") ||
    msg.includes("network")
  );
}

export async function queryMobileRecords(options: {
  recordTypes: PortalRecordType[];
  limit: number;
  offset: number;
  search?: string;
  statusFilter?: string;
  departmentFilter?: string;
  sort?: "newest" | "oldest" | "updated_desc";
  includeTrashed?: boolean;
}): Promise<{ records: PortalRecordWithTimestamps[]; total: number }> {
  const {
    recordTypes,
    limit,
    offset,
    search = "",
    statusFilter = "",
    departmentFilter = "",
    sort = "newest",
    includeTrashed = false,
  } = options;

  const fallback = async () => {
    const res = includeTrashed
      ? await getAdminTrashRecords(limit, offset, search)
      : await getAdminPortalRecords(recordTypes, limit, offset, search, false);
    const rows = res.records
      .filter((r) => !statusFilter || r.data.status === statusFilter || r.data.membershipStatus === statusFilter || r.data.paymentStatus === statusFilter)
      .filter((r) => !departmentFilter || r.data.department === departmentFilter);
    return {
      records: rows.map((r) => ({
        id: r.id,
        recordType: r.recordType,
        data: r.data,
        createdAt: r.createdAt,
        updatedAt: r.createdAt,
        trashedAt: r.trashedAt || null,
      })),
      total: res.total,
    };
  };

  if (!isSupabaseConfigured()) return fallback();

  try {
    let query = getSupabaseAdmin()
      .from("portal_records")
      .select("id,record_type,data,created_at,updated_at,trashed_at", { count: "exact" })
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

    if (statusFilter) {
      query = query.or(
        `data->>status.eq."${statusFilter}",data->>membershipStatus.eq."${statusFilter}",data->>paymentStatus.eq."${statusFilter}"`
      );
    }

    if (departmentFilter) {
      query = query.eq("data->>department", departmentFilter);
    }

    const orderColumn = sort === "updated_desc" ? "updated_at" : "created_at";
    const ascending = sort === "oldest";

    const { data, count, error } = await query
      .order(orderColumn, { ascending })
      .range(offset, offset + limit - 1);

    if (error) {
      throw new Error(`Could not query records: ${error.message}`);
    }

    return {
      records: (data || []).map((row) => ({
        id: row.id,
        recordType: row.record_type as PortalRecordType,
        data: row.data as Record<string, unknown>,
        createdAt: row.created_at,
        updatedAt: row.updated_at || row.created_at,
        trashedAt: row.trashed_at,
      })),
      total: count || 0,
    };
  } catch (err) {
    if (isNetworkUnavailable(err)) return fallback();
    throw err;
  }
}

export async function getMobileRecordWithTimestamps(
  recordType: PortalRecordType,
  id: string
): Promise<PortalRecordWithTimestamps | null> {
  const fallback = async () => {
    const data = await getPortalRecord(recordType, id);
    if (!data) return null;
    const now = new Date().toISOString();
    return {
      id,
      recordType,
      data,
      createdAt: now,
      updatedAt: now,
      trashedAt: null,
    };
  };

  if (!isSupabaseConfigured()) return fallback();

  try {
    const { data, error } = await getSupabaseAdmin()
      .from("portal_records")
      .select("id,record_type,data,created_at,updated_at,trashed_at")
      .eq("id", id)
      .eq("record_type", recordType)
      .is("trashed_at", null)
      .maybeSingle();

    if (error) throw new Error(`Could not load ${recordType} record: ${error.message}`);
    if (!data) return null;

    return {
      id: data.id,
      recordType: data.record_type as PortalRecordType,
      data: data.data as Record<string, unknown>,
      createdAt: data.created_at,
      updatedAt: rowTimestamp(data.updated_at, data.created_at),
      trashedAt: data.trashed_at,
    };
  } catch (err) {
    if (isNetworkUnavailable(err)) return fallback();
    throw err;
  }
}

function rowTimestamp(updatedAt: unknown, createdAt: string): string {
  return typeof updatedAt === "string" && updatedAt ? updatedAt : createdAt;
}

export async function getRecentAttendanceForMobile(limit = 10): Promise<
  Array<{
    id: string;
    regNumber: string;
    fullName: string;
    yearOfStudy: string;
    sessionDate: string;
    sessionTopic: string;
    timestamp: string;
    verified: boolean;
  }>
> {
  if (!isSupabaseConfigured()) return [];

  try {
    const { data, error } = await getSupabaseAdmin()
      .from("portal_records")
      .select("id,data,created_at")
      .eq("record_type", "roll_call")
      .is("trashed_at", null)
      .order("created_at", { ascending: false })
      .limit(limit);

    if (error) throw new Error(`Could not load recent attendance: ${error.message}`);

    return (data || []).map((row) => {
      const d = (row.data || {}) as Record<string, unknown>;
      return {
        id: row.id,
        regNumber: String(d.regNumber || ""),
        fullName: String(d.fullName || ""),
        yearOfStudy: String(d.yearOfStudy || ""),
        sessionDate: String(d.sessionDate || ""),
        sessionTopic: String(d.sessionTopic || ""),
        timestamp: String(d.timestamp || ""),
        verified: d.verified === true,
      };
    });
  } catch (err) {
    if (isNetworkUnavailable(err)) return [];
    throw err;
  }
}

export async function getMobileAuditEvents(
  limit: number,
  offset: number,
  actorEmail = "",
  actionFilter = ""
): Promise<{
  events: Array<{
    id: number;
    actorEmail: string;
    action: string;
    resourceType: string | null;
    resourceId: string | null;
    createdAt: string;
  }>;
  total: number;
}> {
  if (!isSupabaseConfigured()) return { events: [], total: 0 };

  try {
    let query = getSupabaseAdmin()
      .from("portal_admin_audit_events")
      .select("id,actor_email,action,resource_type,resource_id,created_at", { count: "exact" });

    if (actorEmail) query = query.ilike("actor_email", `%${actorEmail}%`);
    if (actionFilter) query = query.ilike("action", `%${actionFilter}%`);

    const { data, count, error } = await query
      .order("created_at", { ascending: false })
      .range(offset, offset + limit - 1);

    if (error) throw new Error(`Could not load audit events: ${error.message}`);

    return {
      events: (data || []).map((row) => ({
        id: row.id,
        actorEmail: row.actor_email,
        action: row.action,
        resourceType: row.resource_type,
        resourceId: row.resource_id,
        createdAt: row.created_at,
      })),
      total: count || 0,
    };
  } catch (err) {
    if (isNetworkUnavailable(err)) return { events: [], total: 0 };
    throw err;
  }
}
