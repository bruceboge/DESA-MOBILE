import { NextResponse } from "next/server";
import {
  isAdminSessionValid,
  isSameOriginRequest,
  recordAdminAction,
} from "@/lib/adminAuth";
import {
  listAdminNotifications,
  markAdminNotificationsRead,
} from "@/lib/adminNotifications";

export const dynamic = "force-dynamic";

const VALID_NOTIFICATION_ID = /^(article|gala|contact):[A-Za-z0-9_-]{1,200}$/;

export async function GET(request: Request) {
  try {
    if (!(await isAdminSessionValid(request))) {
      return NextResponse.json(
        { error: "Unauthorized access." },
        { status: 401, headers: { "Cache-Control": "no-store" } }
      );
    }

    const payload = await listAdminNotifications();
    return NextResponse.json(payload, {
      headers: { "Cache-Control": "no-store" },
    });
  } catch (err) {
    console.error("[adminNotifications] Failed to load notifications:", err);
    return NextResponse.json(
      { error: "Could not load admin notifications." },
      { status: 503, headers: { "Cache-Control": "no-store" } }
    );
  }
}

export async function PATCH(request: Request) {
  try {
    if (!isSameOriginRequest(request)) {
      return NextResponse.json(
        { error: "Cross-origin requests are not allowed." },
        { status: 403, headers: { "Cache-Control": "no-store" } }
      );
    }

    if (!(await isAdminSessionValid(request))) {
      return NextResponse.json(
        { error: "Unauthorized." },
        { status: 401, headers: { "Cache-Control": "no-store" } }
      );
    }

    const contentLength = Number(request.headers.get("content-length") || 0);
    if (contentLength > 16 * 1024) {
      return NextResponse.json(
        { error: "Notification update request is too large." },
        { status: 413, headers: { "Cache-Control": "no-store" } }
      );
    }

    const body = await request.json();
    const action = body?.action;

    if (action === "markAllRead") {
      await recordAdminAction(request, "notifications.mark_all_read", "notification");
      const updated = await markAdminNotificationsRead("all");
      return NextResponse.json(updated, {
        headers: { "Cache-Control": "no-store" },
      });
    }

    if (action === "markRead") {
      const ids: string[] = Array.isArray(body?.ids)
        ? body.ids
        : typeof body?.id === "string"
          ? [body.id]
          : [];

      if (
        ids.length === 0 ||
        ids.length > 50 ||
        ids.some((id) => typeof id !== "string" || !VALID_NOTIFICATION_ID.test(id))
      ) {
        return NextResponse.json(
          { error: "Invalid notification identifier." },
          { status: 400, headers: { "Cache-Control": "no-store" } }
        );
      }

      await recordAdminAction(
        request,
        "notifications.mark_read",
        "notification",
        ids.length === 1 ? ids[0] : `${ids.length}_items`
      );
      const updated = await markAdminNotificationsRead(ids);
      return NextResponse.json(updated, {
        headers: { "Cache-Control": "no-store" },
      });
    }

    return NextResponse.json(
      { error: "Unknown notification action." },
      { status: 400, headers: { "Cache-Control": "no-store" } }
    );
  } catch (err) {
    console.error("[adminNotifications] Failed to update notifications:", err);
    return NextResponse.json(
      { error: "Could not update notification state." },
      { status: 500, headers: { "Cache-Control": "no-store" } }
    );
  }
}
