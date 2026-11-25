import "server-only";
import type { RealtimeChannel } from "@supabase/supabase-js";
import { getSupabaseAdmin, isSupabaseConfigured } from "@/lib/supabaseAdmin";
import {
  buildNotificationId,
  classifyPortalRecordToNotification,
  NOTIFIABLE_RECORD_TYPES,
  type AdminNotificationCategory,
  type AdminNotificationStreamEvent,
} from "@/lib/adminNotificationTypes";

export type NotificationBusListener = (event: AdminNotificationStreamEvent) => void;

interface AdminNotificationBusState {
  listeners: Set<NotificationBusListener>;
  memoryReadIds: Set<string>;
  lastSignatureByKey: Map<string, string>;
  readStoreOffline: boolean;
  realtimeChannel: RealtimeChannel | null;
}

const globalState = globalThis as typeof globalThis & {
  __desaAdminNotificationBus?: AdminNotificationBusState;
};

function getBusState(): AdminNotificationBusState {
  if (!globalState.__desaAdminNotificationBus) {
    globalState.__desaAdminNotificationBus = {
      listeners: new Set(),
      memoryReadIds: new Set(),
      lastSignatureByKey: new Map(),
      readStoreOffline: false,
      realtimeChannel: null,
    };
  }
  return globalState.__desaAdminNotificationBus;
}

export function isNotificationReadStoreOfflineError(err: unknown): boolean {
  const msg = (err instanceof Error ? err.message : String(err)).toLowerCase();
  return (
    msg.includes("supabase is not configured") ||
    msg.includes("fetch failed") ||
    msg.includes("enotfound") ||
    msg.includes("econnrefused") ||
    msg.includes("etimedout") ||
    msg.includes("eai_again") ||
    msg.includes("network") ||
    msg.includes("does not exist") ||
    msg.includes("could not find the table")
  );
}

export function getMemoryReadNotificationIds(): Set<string> {
  return getBusState().memoryReadIds;
}

export function isReadStoreOffline(): boolean {
  return getBusState().readStoreOffline;
}

export function markReadStoreOffline(): void {
  getBusState().readStoreOffline = true;
}

export function broadcastNotificationEvent(
  event: AdminNotificationStreamEvent
): void {
  const state = getBusState();
  for (const listener of state.listeners) {
    try {
      listener(event);
    } catch (err) {
      console.error("[adminNotifications] Subscriber delivery failed:", err);
    }
  }
}

function shouldEmitSignature(key: string, signature: string): boolean {
  const state = getBusState();
  const previous = state.lastSignatureByKey.get(key);
  if (previous === signature) return false;
  state.lastSignatureByKey.set(key, signature);
  if (state.lastSignatureByKey.size > 1000) {
    const firstKey = state.lastSignatureByKey.keys().next().value;
    if (firstKey) state.lastSignatureByKey.delete(firstKey);
  }
  return true;
}

async function isNotificationReadInStorage(notificationId: string): Promise<boolean> {
  const state = getBusState();
  if (!isSupabaseConfigured() || state.readStoreOffline) {
    return state.memoryReadIds.has(notificationId);
  }
  try {
    const { data, error } = await getSupabaseAdmin()
      .from("portal_admin_notification_reads")
      .select("notification_id")
      .eq("notification_id", notificationId)
      .maybeSingle();
    if (error) {
      if (isNotificationReadStoreOfflineError(error)) {
        state.readStoreOffline = true;
        return state.memoryReadIds.has(notificationId);
      }
      throw new Error(error.message);
    }
    return Boolean(data);
  } catch (err) {
    if (isNotificationReadStoreOfflineError(err)) {
      state.readStoreOffline = true;
      return state.memoryReadIds.has(notificationId);
    }
    return state.memoryReadIds.has(notificationId);
  }
}

async function clearNotificationReadStatus(notificationId: string): Promise<void> {
  const state = getBusState();
  state.memoryReadIds.delete(notificationId);
  if (!isSupabaseConfigured() || state.readStoreOffline) return;
  try {
    const { error } = await getSupabaseAdmin()
      .from("portal_admin_notification_reads")
      .delete()
      .eq("notification_id", notificationId);
    if (error && isNotificationReadStoreOfflineError(error)) {
      state.readStoreOffline = true;
    }
  } catch (err) {
    if (isNotificationReadStoreOfflineError(err)) {
      state.readStoreOffline = true;
    }
  }
}

export async function publishNotificationForRecord(params: {
  recordType: string;
  id: string;
  data?: Record<string, unknown>;
  createdAt?: string;
  trashedAt?: string | null;
  removed?: boolean;
}): Promise<void> {
  const { recordType, id, data, createdAt, trashedAt, removed } = params;
  if (!id || !NOTIFIABLE_RECORD_TYPES.has(recordType)) return;

  const category = recordType as AdminNotificationCategory;
  const notificationId = buildNotificationId(category, id);
  const serverTime = new Date().toISOString();

  if (removed || trashedAt || !data) {
    if (!shouldEmitSignature(notificationId, "resolved")) return;
    await clearNotificationReadStatus(notificationId);
    broadcastNotificationEvent({
      type: "resolved",
      id: notificationId,
      recordId: id,
      category,
      serverTime,
    });
    return;
  }

  const classified = classifyPortalRecordToNotification({
    id,
    recordType,
    data,
    createdAt,
    trashedAt,
    read: false,
  });

  if (!classified) {
    if (!shouldEmitSignature(notificationId, "resolved")) return;
    await clearNotificationReadStatus(notificationId);
    broadcastNotificationEvent({
      type: "resolved",
      id: notificationId,
      recordId: id,
      category,
      serverTime,
    });
    return;
  }

  // If a pending gala registration transitions into "Pending verification" (e.g. M-Pesa ref submitted),
  // clear any prior read mark so admins are alerted immediately.
  if (
    category === "gala" &&
    classified.status === "Pending verification"
  ) {
    const previousSig = getBusState().lastSignatureByKey.get(notificationId);
    if (previousSig && !previousSig.startsWith("Pending verification|")) {
      await clearNotificationReadStatus(notificationId);
    }
  }

  const signature = `${classified.status}|${classified.priority}|${classified.subtitle}`;
  if (!shouldEmitSignature(notificationId, signature)) return;

  const alreadyRead = await isNotificationReadInStorage(notificationId);
  broadcastNotificationEvent({
    type: "upsert",
    notification: {
      ...classified,
      read: alreadyRead,
    },
    serverTime,
  });
}

function ensureSupabaseRealtimeSubscription(): void {
  const state = getBusState();
  if (state.realtimeChannel || !isSupabaseConfigured() || state.readStoreOffline) {
    return;
  }

  try {
    const supabase = getSupabaseAdmin();
    const channel = supabase
      .channel("desa-admin-portal-notifications")
      .on(
        "postgres_changes",
        {
          event: "*",
          schema: "public",
          table: "portal_records",
        },
        (payload) => {
          const eventType = payload.eventType;
          if (eventType === "DELETE") {
            const oldRow = payload.old as { id?: unknown; record_type?: unknown } | null;
            if (
              oldRow &&
              typeof oldRow.id === "string" &&
              typeof oldRow.record_type === "string"
            ) {
              void publishNotificationForRecord({
                recordType: oldRow.record_type,
                id: oldRow.id,
                removed: true,
              });
            }
            return;
          }

          const newRow = payload.new as {
            id?: unknown;
            record_type?: unknown;
            data?: unknown;
            created_at?: unknown;
            trashed_at?: unknown;
          } | null;

          if (
            newRow &&
            typeof newRow.id === "string" &&
            typeof newRow.record_type === "string" &&
            typeof newRow.data === "object" &&
            newRow.data !== null
          ) {
            void publishNotificationForRecord({
              recordType: newRow.record_type,
              id: newRow.id,
              data: newRow.data as Record<string, unknown>,
              createdAt:
                typeof newRow.created_at === "string" ? newRow.created_at : undefined,
              trashedAt:
                typeof newRow.trashed_at === "string" ? newRow.trashed_at : null,
            });
          }
        }
      )
      .subscribe((status) => {
        if (status === "CHANNEL_ERROR" || status === "TIMED_OUT") {
          console.warn(
            "[adminNotifications] Supabase Realtime unavailable; continuing with server mutation bus."
          );
        }
      });

    state.realtimeChannel = channel;
  } catch (err) {
    console.warn("[adminNotifications] Could not attach Supabase Realtime listener:", err);
  }
}

export function subscribeAdminNotificationBus(
  listener: NotificationBusListener
): () => void {
  const state = getBusState();
  state.listeners.add(listener);
  ensureSupabaseRealtimeSubscription();

  return () => {
    state.listeners.delete(listener);
    if (state.listeners.size === 0 && state.realtimeChannel) {
      const channel = state.realtimeChannel;
      state.realtimeChannel = null;
      try {
        void getSupabaseAdmin().removeChannel(channel);
      } catch {
        // Ignore cleanup errors during shutdown or offline mode.
      }
    }
  };
}
