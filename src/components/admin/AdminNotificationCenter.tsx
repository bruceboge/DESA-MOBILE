"use client";

import React, { useCallback, useEffect, useMemo, useRef, useState } from "react";
import {
  AlertCircleIcon,
  ArrowRightIcon,
  BellIcon,
  CheckCircleIcon,
  CloseIcon,
  CreditCardIcon,
  FileTextIcon,
} from "@/components/Icons";
import {
  sortAdminNotifications,
  summarizeNotifications,
  type AdminNotificationCategory,
  type AdminNotificationItem,
  type AdminNotificationStreamEvent,
} from "@/lib/adminNotificationTypes";
import type { RecordGroup } from "@/components/AdminRecordsManager";

type NavigateTargetTab = "overview" | "blog" | "news" | "gallery" | "meetings" | "records";

interface AdminNotificationCenterProps {
  onNavigate: (tab: NavigateTargetTab, group?: RecordGroup) => void;
  onLiveActivity?: (category: AdminNotificationCategory) => void;
  onSessionExpired?: () => void;
}

type CategoryFilter = "all" | AdminNotificationCategory;
type ConnectionState = "connecting" | "live" | "reconnecting";

const SOUND_PREF_KEY = "desa-admin-alert-sound";
const DESKTOP_PREF_KEY = "desa-admin-alert-desktop";

function formatRelativeTime(isoDate: string): string {
  const timestamp = new Date(isoDate).getTime();
  if (Number.isNaN(timestamp)) return "Just now";
  const diffSeconds = Math.max(0, Math.floor((Date.now() - timestamp) / 1000));
  if (diffSeconds < 60) return "Just now";
  const diffMinutes = Math.floor(diffSeconds / 60);
  if (diffMinutes < 60) return `${diffMinutes}m ago`;
  const diffHours = Math.floor(diffMinutes / 60);
  if (diffHours < 24) return `${diffHours}h ago`;
  const diffDays = Math.floor(diffHours / 24);
  if (diffDays < 7) return `${diffDays}d ago`;
  return new Intl.DateTimeFormat("en-KE", {
    timeZone: "Africa/Nairobi",
    month: "short",
    day: "numeric",
  }).format(new Date(timestamp));
}

function playNotificationTone(priority: AdminNotificationItem["priority"]): void {
  if (typeof window === "undefined") return;
  const AudioCtx =
    window.AudioContext ||
    (window as Window & { webkitAudioContext?: typeof AudioContext }).webkitAudioContext;
  if (!AudioCtx) return;

  try {
    const ctx = new AudioCtx();
    const osc = ctx.createOscillator();
    const gain = ctx.createGain();
    osc.type = "sine";
    osc.frequency.setValueAtTime(priority === "urgent" ? 880 : 660, ctx.currentTime);
    if (priority === "urgent") {
      osc.frequency.setValueAtTime(1046, ctx.currentTime + 0.09);
    }
    gain.gain.setValueAtTime(0.06, ctx.currentTime);
    gain.gain.exponentialRampToValueAtTime(0.001, ctx.currentTime + 0.22);
    osc.connect(gain);
    gain.connect(ctx.destination);
    osc.start();
    osc.stop(ctx.currentTime + 0.23);
    osc.onended = () => {
      void ctx.close().catch(() => {});
    };
  } catch {
    // Browser autoplay policy may block sound before interaction.
  }
}

export default function AdminNotificationCenter({
  onNavigate,
  onLiveActivity,
  onSessionExpired,
}: AdminNotificationCenterProps) {
  const [isOpen, setIsOpen] = useState(false);
  const [filter, setFilter] = useState<CategoryFilter>("all");
  const [notifications, setNotifications] = useState<AdminNotificationItem[]>([]);
  const [liveToasts, setLiveToasts] = useState<AdminNotificationItem[]>([]);
  const [connectionState, setConnectionState] = useState<ConnectionState>("connecting");
  const [isMutating, setIsMutating] = useState(false);
  const [soundEnabled, setSoundEnabled] = useState(false);
  const [desktopEnabled, setDesktopEnabled] = useState(false);

  const panelRef = useRef<HTMLDivElement | null>(null);
  const initializedRef = useRef(false);
  const knownSignaturesRef = useRef<Map<string, string>>(new Map());
  const soundEnabledRef = useRef(false);
  const desktopEnabledRef = useRef(false);
  const onLiveActivityRef = useRef(onLiveActivity);
  const onSessionExpiredRef = useRef(onSessionExpired);

  useEffect(() => {
    soundEnabledRef.current = soundEnabled;
  }, [soundEnabled]);

  useEffect(() => {
    desktopEnabledRef.current = desktopEnabled;
  }, [desktopEnabled]);

  useEffect(() => {
    onLiveActivityRef.current = onLiveActivity;
  }, [onLiveActivity]);

  useEffect(() => {
    onSessionExpiredRef.current = onSessionExpired;
  }, [onSessionExpired]);

  // Restore saved alert preferences asynchronously after mount
  useEffect(() => {
    const timer = window.setTimeout(() => {
      try {
        setSoundEnabled(localStorage.getItem(SOUND_PREF_KEY) === "true");
        const desktopPref = localStorage.getItem(DESKTOP_PREF_KEY) === "true";
        const granted =
          typeof Notification !== "undefined" && Notification.permission === "granted";
        setDesktopEnabled(desktopPref && granted);
      } catch {
        // Ignore storage access errors
      }
    }, 0);
    return () => window.clearTimeout(timer);
  }, []);

  // Close popover when clicking outside or pressing Escape
  useEffect(() => {
    if (!isOpen) return;
    const handlePointerDown = (event: MouseEvent) => {
      if (panelRef.current && !panelRef.current.contains(event.target as Node)) {
        setIsOpen(false);
      }
    };
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === "Escape") setIsOpen(false);
    };
    document.addEventListener("mousedown", handlePointerDown);
    document.addEventListener("keydown", handleKeyDown);
    return () => {
      document.removeEventListener("mousedown", handlePointerDown);
      document.removeEventListener("keydown", handleKeyDown);
    };
  }, [isOpen]);

  const showToastForAlert = useCallback((item: AdminNotificationItem) => {
    setLiveToasts((prev) => {
      const next = [item, ...prev.filter((existing) => existing.id !== item.id)];
      return next.slice(0, 3);
    });

    if (item.priority !== "urgent") {
      window.setTimeout(() => {
        setLiveToasts((prev) => prev.filter((toast) => toast.id !== item.id));
      }, 9000);
    }

    if (soundEnabledRef.current) {
      playNotificationTone(item.priority);
    }

    if (
      desktopEnabledRef.current &&
      typeof Notification !== "undefined" &&
      Notification.permission === "granted"
    ) {
      try {
        const browserNotification = new Notification(`DESA Admin · ${item.title}`, {
          body: item.subtitle,
          tag: item.id,
        });
        browserNotification.onclick = () => {
          window.focus();
          browserNotification.close();
        };
      } catch {
        // Ignore desktop notification errors
      }
    }
  }, []);

  // Subscribe to Server-Sent Events stream
  useEffect(() => {
    let closed = false;
    let source: EventSource | null = null;
    let reconnectTimer: number | null = null;

    const connect = () => {
      if (closed) return;
      source = new EventSource("/api/admin/notifications/stream", {
        withCredentials: true,
      });

      source.addEventListener("notifications:init", (rawEvent) => {
        if (closed) return;
        try {
          const payload = JSON.parse((rawEvent as MessageEvent<string>).data) as Extract<
            AdminNotificationStreamEvent,
            { type: "init" }
          >;
          const sorted = sortAdminNotifications(payload.notifications || []);
          const signatures = new Map<string, string>();
          for (const item of sorted) {
            signatures.set(item.id, `${item.status}|${item.priority}`);
          }
          knownSignaturesRef.current = signatures;
          initializedRef.current = true;
          setNotifications(sorted);
          setConnectionState("live");
        } catch {
          // Ignore malformed frame
        }
      });

      source.addEventListener("notification:upsert", (rawEvent) => {
        if (closed) return;
        try {
          const payload = JSON.parse((rawEvent as MessageEvent<string>).data) as Extract<
            AdminNotificationStreamEvent,
            { type: "upsert" }
          >;
          const incoming = payload.notification;
          if (!incoming) return;

          const signature = `${incoming.status}|${incoming.priority}`;
          const prevSignature = knownSignaturesRef.current.get(incoming.id);
          knownSignaturesRef.current.set(incoming.id, signature);

          setNotifications((prev) => {
            const without = prev.filter((item) => item.id !== incoming.id);
            return sortAdminNotifications([incoming, ...without]);
          });

          if (
            initializedRef.current &&
            !incoming.read &&
            prevSignature !== signature
          ) {
            showToastForAlert(incoming);
            onLiveActivityRef.current?.(incoming.category);
          }
        } catch {
          // Ignore malformed frame
        }
      });

      source.addEventListener("notification:resolved", (rawEvent) => {
        if (closed) return;
        try {
          const payload = JSON.parse((rawEvent as MessageEvent<string>).data) as Extract<
            AdminNotificationStreamEvent,
            { type: "resolved" }
          >;
          if (!payload?.id) return;
          knownSignaturesRef.current.delete(payload.id);
          setNotifications((prev) => prev.filter((item) => item.id !== payload.id));
          setLiveToasts((prev) => prev.filter((item) => item.id !== payload.id));
          onLiveActivityRef.current?.(payload.category);
        } catch {
          // Ignore malformed frame
        }
      });

      source.addEventListener("notifications:read_state", (rawEvent) => {
        if (closed) return;
        try {
          const payload = JSON.parse((rawEvent as MessageEvent<string>).data) as Extract<
            AdminNotificationStreamEvent,
            { type: "read_state" }
          >;
          setNotifications((prev) => {
            const updated = prev.map((item) => {
              if (payload.ids === "all" || payload.ids.includes(item.id)) {
                return { ...item, read: true };
              }
              return item;
            });
            return sortAdminNotifications(updated);
          });
        } catch {
          // Ignore malformed frame
        }
      });

      source.onopen = () => {
        if (!closed) setConnectionState("live");
      };

      source.onerror = async () => {
        if (closed) return;
        setConnectionState("reconnecting");
        if (source?.readyState === EventSource.CLOSED) {
          try {
            const check = await fetch("/api/admin/session", { cache: "no-store" });
            if (check.status === 401) {
              closed = true;
              onSessionExpiredRef.current?.();
              return;
            }
          } catch {
            // Network hiccup, retry connection
          }
          if (!closed && reconnectTimer === null) {
            reconnectTimer = window.setTimeout(() => {
              reconnectTimer = null;
              connect();
            }, 5000);
          }
        }
      };
    };

    connect();

    return () => {
      closed = true;
      if (reconnectTimer !== null) {
        window.clearTimeout(reconnectTimer);
      }
      source?.close();
    };
  }, [showToastForAlert]);

  const markRead = useCallback(async (ids: string[] | "all") => {
    // Optimistic local state update
    setNotifications((prev) =>
      sortAdminNotifications(
        prev.map((item) =>
          ids === "all" || ids.includes(item.id) ? { ...item, read: true } : item
        )
      )
    );
    if (ids !== "all") {
      setLiveToasts((prev) => prev.filter((item) => !ids.includes(item.id)));
    } else {
      setLiveToasts([]);
    }

    try {
      setIsMutating(true);
      const res = await fetch("/api/admin/notifications", {
        method: "PATCH",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(
          ids === "all" ? { action: "markAllRead" } : { action: "markRead", ids }
        ),
      });
      if (res.status === 401) {
        onSessionExpiredRef.current?.();
        return;
      }
      if (res.ok) {
        const data = (await res.json()) as { notifications?: AdminNotificationItem[] };
        if (Array.isArray(data.notifications)) {
          setNotifications(sortAdminNotifications(data.notifications));
        }
      }
    } catch {
      // SSE or next sync will reconcile
    } finally {
      setIsMutating(false);
    }
  }, []);

  const handleOpenItem = useCallback(
    (item: AdminNotificationItem) => {
      if (!item.read) {
        void markRead([item.id]);
      } else {
        setLiveToasts((prev) => prev.filter((toast) => toast.id !== item.id));
      }
      setIsOpen(false);
      onNavigate(item.targetTab, item.targetGroup);
    },
    [markRead, onNavigate]
  );

  const toggleSound = () => {
    const next = !soundEnabled;
    setSoundEnabled(next);
    try {
      localStorage.setItem(SOUND_PREF_KEY, String(next));
    } catch {
      // Ignore storage failures
    }
    if (next) playNotificationTone("normal");
  };

  const toggleDesktopAlerts = async () => {
    if (desktopEnabled) {
      setDesktopEnabled(false);
      try {
        localStorage.setItem(DESKTOP_PREF_KEY, "false");
      } catch {
        // Ignore storage failures
      }
      return;
    }

    if (typeof Notification === "undefined") return;
    let permission = Notification.permission;
    if (permission === "default") {
      permission = await Notification.requestPermission();
    }
    const granted = permission === "granted";
    setDesktopEnabled(granted);
    try {
      localStorage.setItem(DESKTOP_PREF_KEY, String(granted));
    } catch {
      // Ignore storage failures
    }
  };

  const { unreadCount, urgentCount } = useMemo(
    () => summarizeNotifications(notifications),
    [notifications]
  );

  const categoryCounts = useMemo(() => {
    const counts = { all: notifications.length, article: 0, gala: 0, contact: 0 };
    for (const item of notifications) {
      counts[item.category] += 1;
    }
    return counts;
  }, [notifications]);

  const visibleNotifications = useMemo(() => {
    if (filter === "all") return notifications;
    return notifications.filter((item) => item.category === filter);
  }, [filter, notifications]);

  return (
    <>
      <div className="relative" ref={panelRef}>
        <button
          type="button"
          onClick={() => setIsOpen((prev) => !prev)}
          aria-expanded={isOpen}
          aria-haspopup="dialog"
          aria-label={`Admin notifications${unreadCount > 0 ? `, ${unreadCount} unread` : ""}`}
          className={`relative inline-flex min-h-11 items-center gap-2.5 rounded-xl border px-3.5 py-2.5 text-sm font-semibold transition ${
            urgentCount > 0
              ? "border-rose-400/50 bg-rose-500/15 text-rose-100 hover:bg-rose-500/25"
              : unreadCount > 0
                ? "border-[#e5a93c]/45 bg-[#e5a93c]/15 text-[#f6c867] hover:bg-[#e5a93c]/25"
                : "border-white/15 bg-white/5 text-white hover:bg-white/10"
          }`}
        >
          <span className="relative flex items-center justify-center">
            <BellIcon className="h-4 w-4" />
            {urgentCount > 0 && (
              <span className="absolute -right-1 -top-1 flex h-2 w-2">
                <span className="absolute inline-flex h-full w-full animate-ping rounded-full bg-rose-400 opacity-75" />
                <span className="relative inline-flex h-2 w-2 rounded-full bg-rose-500" />
              </span>
            )}
          </span>
          <span className="hidden sm:inline">Alerts</span>
          <span
            className={`inline-flex min-w-5 items-center justify-center rounded-full px-1.5 py-0.5 text-[11px] font-bold tabular-nums ${
              urgentCount > 0
                ? "bg-rose-500 text-white"
                : unreadCount > 0
                  ? "bg-[#e5a93c] text-[#071325]"
                  : "bg-white/10 text-slate-300"
            }`}
          >
            {unreadCount}
          </span>
          <span
            title={
              connectionState === "live"
                ? "Real-time stream active"
                : connectionState === "connecting"
                  ? "Connecting to alert stream"
                  : "Reconnecting to alert stream"
            }
            className={`h-2 w-2 rounded-full ${
              connectionState === "live"
                ? "bg-emerald-400"
                : "animate-pulse bg-amber-400"
            }`}
          />
        </button>

        {isOpen && (
          <div
            role="dialog"
            aria-label="Real-time admin notifications"
            className="fixed inset-x-3 top-20 z-40 overflow-hidden rounded-2xl border border-slate-200 bg-white text-slate-800 shadow-2xl sm:absolute sm:inset-x-auto sm:right-0 sm:top-full sm:mt-2 sm:w-[440px]"
          >
            <div className="flex items-center justify-between gap-3 border-b border-slate-100 bg-[#071325] px-4 py-3.5 text-white">
              <div>
                <div className="flex items-center gap-2">
                  <h2 className="text-sm font-bold">Live Alert Center</h2>
                  <span
                    className={`inline-flex items-center gap-1 rounded-full px-2 py-0.5 text-[10px] font-bold uppercase tracking-wider ${
                      connectionState === "live"
                        ? "bg-emerald-500/20 text-emerald-300"
                        : "bg-amber-500/20 text-amber-200"
                    }`}
                  >
                    <span
                      className={`h-1.5 w-1.5 rounded-full ${
                        connectionState === "live" ? "bg-emerald-400" : "bg-amber-300"
                      }`}
                    />
                    {connectionState === "live" ? "Live" : "Syncing"}
                  </span>
                </div>
                <p className="mt-0.5 text-[11px] text-slate-300">
                  {unreadCount === 0
                    ? "All alerts reviewed"
                    : `${unreadCount} unread${urgentCount > 0 ? ` · ${urgentCount} urgent` : ""}`}
                </p>
              </div>
              <div className="flex items-center gap-1.5">
                {unreadCount > 0 && (
                  <button
                    type="button"
                    disabled={isMutating}
                    onClick={() => void markRead("all")}
                    className="rounded-lg border border-white/15 bg-white/10 px-2.5 py-1.5 text-[11px] font-semibold text-white transition hover:bg-white/20 disabled:opacity-50"
                  >
                    Mark all read
                  </button>
                )}
                <button
                  type="button"
                  onClick={() => setIsOpen(false)}
                  aria-label="Close notifications"
                  className="rounded-lg p-1.5 text-slate-300 transition hover:bg-white/10 hover:text-white"
                >
                  <CloseIcon className="h-4 w-4" />
                </button>
              </div>
            </div>

            {/* Category Filters & Alert Controls */}
            <div className="border-b border-slate-100 bg-slate-50 px-3 py-2.5">
              <div className="flex flex-wrap gap-1.5">
                {(
                  [
                    { id: "all", label: "All", count: categoryCounts.all },
                    { id: "article", label: "Articles", count: categoryCounts.article },
                    { id: "gala", label: "Gala", count: categoryCounts.gala },
                    { id: "contact", label: "Urgent Contacts", count: categoryCounts.contact },
                  ] as const
                ).map((tab) => (
                  <button
                    key={tab.id}
                    type="button"
                    onClick={() => setFilter(tab.id)}
                    className={`inline-flex items-center gap-1.5 rounded-lg px-2.5 py-1 text-xs font-semibold transition ${
                      filter === tab.id
                        ? "bg-[#071325] text-white"
                        : "bg-white text-slate-600 ring-1 ring-slate-200 hover:bg-slate-100"
                    }`}
                  >
                    <span>{tab.label}</span>
                    <span
                      className={`rounded-full px-1.5 py-0.2 text-[10px] ${
                        filter === tab.id
                          ? "bg-white/20 text-[#f6c867]"
                          : "bg-slate-100 text-slate-500"
                      }`}
                    >
                      {tab.count}
                    </span>
                  </button>
                ))}
              </div>
              <div className="mt-2 flex items-center justify-between gap-2 text-[11px] text-slate-500">
                <button
                  type="button"
                  onClick={toggleSound}
                  className="font-medium hover:text-slate-800"
                >
                  Chime: <span className="font-bold text-slate-700">{soundEnabled ? "On" : "Off"}</span>
                </button>
                <button
                  type="button"
                  onClick={() => void toggleDesktopAlerts()}
                  className="font-medium hover:text-slate-800"
                >
                  Desktop alerts:{" "}
                  <span className="font-bold text-slate-700">
                    {desktopEnabled ? "On" : "Off"}
                  </span>
                </button>
              </div>
            </div>

            {/* Notification List */}
            <div className="max-h-[400px] divide-y divide-slate-100 overflow-y-auto">
              {visibleNotifications.length === 0 ? (
                <div className="flex flex-col items-center justify-center px-6 py-10 text-center">
                  <CheckCircleIcon className="h-8 w-8 text-emerald-600" />
                  <p className="mt-2 text-sm font-semibold text-slate-800">
                    Nothing pending here
                  </p>
                  <p className="mt-1 text-xs text-slate-500">
                    New article submissions, pending gala seats, and urgent inquiries will appear here immediately.
                  </p>
                </div>
              ) : (
                visibleNotifications.map((item) => {
                  const Icon =
                    item.category === "article"
                      ? FileTextIcon
                      : item.category === "gala"
                        ? CreditCardIcon
                        : AlertCircleIcon;

                  const badgeClass =
                    item.priority === "urgent"
                      ? "bg-rose-100 text-rose-800 border-rose-200"
                      : item.priority === "high"
                        ? "bg-amber-100 text-amber-900 border-amber-200"
                        : "bg-slate-100 text-slate-700 border-slate-200";

                  const iconWrapClass =
                    item.priority === "urgent"
                      ? "bg-rose-50 text-rose-600 border-rose-200"
                      : item.category === "article"
                        ? "bg-amber-50 text-amber-700 border-amber-200"
                        : "bg-sky-50 text-sky-700 border-sky-200";

                  return (
                    <div
                      key={item.id}
                      className={`flex gap-3 px-4 py-3.5 transition ${
                        item.read ? "bg-white opacity-75" : "bg-amber-50/40"
                      }`}
                    >
                      <div
                        className={`mt-0.5 flex h-9 w-9 shrink-0 items-center justify-center rounded-xl border ${iconWrapClass}`}
                      >
                        <Icon className="h-4 w-4" />
                      </div>
                      <div className="min-w-0 flex-1">
                        <div className="flex items-start justify-between gap-2">
                          <div className="flex flex-wrap items-center gap-1.5">
                            {!item.read && (
                              <span
                                aria-label="Unread"
                                className="h-2 w-2 shrink-0 rounded-full bg-[#e5a93c]"
                              />
                            )}
                            <p className="text-xs font-bold text-slate-900">{item.title}</p>
                            <span
                              className={`rounded border px-1.5 py-0.5 text-[10px] font-bold uppercase ${badgeClass}`}
                            >
                              {item.status}
                            </span>
                          </div>
                          <span className="shrink-0 text-[10px] font-medium text-slate-400">
                            {formatRelativeTime(item.createdAt)}
                          </span>
                        </div>
                        <p className="mt-1 line-clamp-2 text-xs text-slate-600">
                          {item.subtitle}
                        </p>
                        <div className="mt-2.5 flex items-center gap-3">
                          <button
                            type="button"
                            onClick={() => handleOpenItem(item)}
                            className="inline-flex items-center gap-1 text-xs font-bold text-[#071325] underline decoration-[#e5a93c] decoration-2 underline-offset-4 hover:text-[#b87a14]"
                          >
                            <span>Open queue</span>
                            <ArrowRightIcon className="h-3 w-3" />
                          </button>
                          {!item.read && (
                            <button
                              type="button"
                              onClick={() => void markRead([item.id])}
                              className="text-[11px] font-semibold text-slate-500 hover:text-slate-800"
                            >
                              Mark read
                            </button>
                          )}
                        </div>
                      </div>
                    </div>
                  );
                })
              )}
            </div>
          </div>
        )}
      </div>

      {/* Real-Time Floating Alert Toast Stack */}
      {liveToasts.length > 0 && (
        <aside
          aria-live="assertive"
          aria-label="Incoming real-time admin alerts"
          className="fixed bottom-4 right-4 z-50 flex w-[calc(100vw-2rem)] max-w-sm flex-col gap-2.5"
        >
          {liveToasts.map((toast) => (
            <div
              key={toast.id}
              className={`rounded-2xl border p-4 shadow-xl backdrop-blur ${
                toast.priority === "urgent"
                  ? "border-rose-300 bg-rose-950 text-white"
                  : "border-[#e5a93c]/40 bg-[#071325] text-white"
              }`}
            >
              <div className="flex items-start justify-between gap-3">
                <div className="min-w-0">
                  <p
                    className={`text-[10px] font-bold uppercase tracking-wider ${
                      toast.priority === "urgent" ? "text-rose-300" : "text-[#e5a93c]"
                    }`}
                  >
                    {toast.priority === "urgent" ? "Urgent Alert" : "Live Update"} · {toast.status}
                  </p>
                  <p className="mt-0.5 text-sm font-bold">{toast.title}</p>
                  <p className="mt-1 line-clamp-2 text-xs text-slate-300">{toast.subtitle}</p>
                </div>
                <button
                  type="button"
                  onClick={() =>
                    setLiveToasts((prev) => prev.filter((item) => item.id !== toast.id))
                  }
                  aria-label="Dismiss alert"
                  className="rounded-lg p-1 text-slate-400 hover:bg-white/10 hover:text-white"
                >
                  <CloseIcon className="h-4 w-4" />
                </button>
              </div>
              <div className="mt-3 flex items-center gap-3">
                <button
                  type="button"
                  onClick={() => handleOpenItem(toast)}
                  className="inline-flex items-center gap-1.5 rounded-lg bg-[#e5a93c] px-3 py-1.5 text-xs font-bold text-[#071325] transition hover:bg-[#d48b12]"
                >
                  <span>Review now</span>
                  <ArrowRightIcon className="h-3.5 w-3.5" />
                </button>
                <button
                  type="button"
                  onClick={() => void markRead([toast.id])}
                  className="text-xs font-semibold text-slate-300 hover:text-white"
                >
                  Acknowledge
                </button>
              </div>
            </div>
          ))}
        </aside>
      )}
    </>
  );
}
