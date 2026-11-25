import "server-only";
import { getAdminPortalRecords } from "@/lib/dataStore";
import { getSupabaseAdmin, isSupabaseConfigured } from "@/lib/supabaseAdmin";
import {
  classifyPortalRecordToNotification,
  sortAdminNotifications,
  summarizeNotifications,
  type AdminNotificationItem,
} from "@/lib/adminNotificationTypes";
import {
  broadcastNotificationEvent,
  getMemoryReadNotificationIds,
  isNotificationReadStoreOfflineError,
  isReadStoreOffline,
  markReadStoreOffline,
  subscribeAdminNotificationBus,
  type NotificationBusListener,
} from "@/lib/adminNotificationBus";

const MAX_FETCH_LIMIT = 200;

async function loadReadNotificationIds(): Promise<Set<string>> {
  const memorySet = getMemoryReadNotificationIds();
  if (!isSupabaseConfigured() || isReadStoreOffline()) {
    return new Set(memorySet);
  }

  try {
    const { data, error } = await getSupabaseAdmin()
      .from("portal_admin_notification_reads")
      .select("notification_id")
      .order("read_at", { ascending: false })
      .limit(1000);

    if (error) {
      if (isNotificationReadStoreOfflineError(error)) {
        markReadStoreOffline();
        return new Set(memorySet);
      }
      throw new Error(`Could not load notification read state: ${error.message}`);
    }

    const merged = new Set(memorySet);
    for (const row of data || []) {
      if (typeof row.notification_id === "string") {
        merged.add(row.notification_id);
      }
    }
    return merged;
  } catch (err) {
    if (isNotificationReadStoreOfflineError(err)) {
      markReadStoreOffline();
      return new Set(memorySet);
    }
    throw err;
  }
}

async function persistReadNotificationIds(
  ids: string[],
  actorEmail?: string
): Promise<void> {
  if (ids.length === 0) return;
  const memorySet = getMemoryReadNotificationIds();
  for (const id of ids) {
    memorySet.add(id);
  }

  if (!isSupabaseConfigured() || isReadStoreOffline()) {
    return;
  }

  const now = new Date().toISOString();
  const rows = ids.map((notificationId) => ({
    notification_id: notificationId,
    actor_email: actorEmail || null,
    read_at: now,
  }));

  try {
    const { error } = await getSupabaseAdmin()
      .from("portal_admin_notification_reads")
      .upsert(rows, { onConflict: "notification_id" });

    if (error) {
      if (isNotificationReadStoreOfflineError(error)) {
        markReadStoreOffline();
        return;
      }
      throw new Error(`Could not persist notification read state: ${error.message}`);
    }
  } catch (err) {
    if (isNotificationReadStoreOfflineError(err)) {
      markReadStoreOffline();
      return;
    }
    throw err;
  }
}

export async function listAdminNotifications(): Promise<{
  notifications: AdminNotificationItem[];
  unreadCount: number;
  urgentCount: number;
  serverTime: string;
}> {
  const [{ records }, readIds] = await Promise.all([
    getAdminPortalRecords(["article", "gala", "contact"], MAX_FETCH_LIMIT, 0),
    loadReadNotificationIds(),
  ]);

  const items: AdminNotificationItem[] = [];
  for (const record of records) {
    const item = classifyPortalRecordToNotification({
      id: record.id,
      recordType: record.recordType,
      data: record.data,
      createdAt: record.createdAt,
      trashedAt: record.trashedAt,
      read: false,
    });
    if (item) {
      items.push({
        ...item,
        read: readIds.has(item.id),
      });
    }
  }

  const sorted = sortAdminNotifications(items);
  const { unreadCount, urgentCount } = summarizeNotifications(sorted);

  return {
    notifications: sorted,
    unreadCount,
    urgentCount,
    serverTime: new Date().toISOString(),
  };
}

export async function markAdminNotificationsRead(
  target: string[] | "all",
  actorEmail?: string
): Promise<{
  notifications: AdminNotificationItem[];
  unreadCount: number;
  urgentCount: number;
  serverTime: string;
}> {
  if (target === "all") {
    const current = await listAdminNotifications();
    const unreadIds = current.notifications
      .filter((item) => !item.read)
      .map((item) => item.id);
    await persistReadNotificationIds(unreadIds, actorEmail);
    broadcastNotificationEvent({
      type: "read_state",
      ids: "all",
      serverTime: new Date().toISOString(),
    });
  } else {
    const validIds = target
      .filter((id) => typeof id === "string" && /^(article|gala|contact):[A-Za-z0-9_-]{1,200}$/.test(id))
      .slice(0, 100);
    await persistReadNotificationIds(validIds, actorEmail);
    if (validIds.length > 0) {
      broadcastNotificationEvent({
        type: "read_state",
        ids: validIds,
        serverTime: new Date().toISOString(),
      });
    }
  }

  return listAdminNotifications();
}

export function subscribeToAdminNotifications(
  listener: NotificationBusListener
): () => void {
  return subscribeAdminNotificationBus(listener);
}
