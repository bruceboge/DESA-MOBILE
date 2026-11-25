import { NextResponse } from "next/server";
import { isAdminSessionValid } from "@/lib/adminAuth";
import {
  listAdminNotifications,
  subscribeToAdminNotifications,
} from "@/lib/adminNotifications";

export const dynamic = "force-dynamic";
export const runtime = "nodejs";

const HEARTBEAT_INTERVAL_MS = 25_000;

export async function GET(request: Request) {
  try {
    if (!(await isAdminSessionValid(request))) {
      return NextResponse.json(
        { error: "Unauthorized access." },
        { status: 401, headers: { "Cache-Control": "no-store" } }
      );
    }
  } catch (err) {
    console.error("[adminNotifications] SSE auth check failed:", err);
    return NextResponse.json(
      { error: "Could not verify admin session." },
      { status: 503, headers: { "Cache-Control": "no-store" } }
    );
  }

  const encoder = new TextEncoder();
  let closed = false;
  let unsubscribe: (() => void) | null = null;
  let heartbeatTimer: ReturnType<typeof setInterval> | null = null;

  const cleanup = () => {
    if (closed) return;
    closed = true;
    if (heartbeatTimer) {
      clearInterval(heartbeatTimer);
      heartbeatTimer = null;
    }
    if (unsubscribe) {
      unsubscribe();
      unsubscribe = null;
    }
  };

  const stream = new ReadableStream<Uint8Array>({
    async start(controller) {
      const enqueue = (chunk: string) => {
        if (closed) return;
        try {
          controller.enqueue(encoder.encode(chunk));
        } catch {
          cleanup();
        }
      };

      const sendEvent = (eventName: string, data: unknown) => {
        enqueue(`event: ${eventName}\ndata: ${JSON.stringify(data)}\n\n`);
      };

      request.signal.addEventListener(
        "abort",
        () => {
          cleanup();
          try {
            controller.close();
          } catch {
            // Stream may already be closed.
          }
        },
        { once: true }
      );

      unsubscribe = subscribeToAdminNotifications((event) => {
        if (event.type === "upsert") {
          sendEvent("notification:upsert", event);
        } else if (event.type === "resolved") {
          sendEvent("notification:resolved", event);
        } else if (event.type === "read_state") {
          sendEvent("notifications:read_state", event);
        }
      });

      heartbeatTimer = setInterval(() => {
        enqueue(`: keepalive ${Date.now()}\n\n`);
      }, HEARTBEAT_INTERVAL_MS);

      try {
        enqueue("retry: 4000\n\n");
        const snapshot = await listAdminNotifications();
        sendEvent("notifications:init", {
          type: "init",
          ...snapshot,
        });
      } catch (err) {
        console.error("[adminNotifications] Failed to emit initial SSE snapshot:", err);
        sendEvent("notifications:error", {
          message: "Could not load initial notification snapshot.",
        });
      }
    },
    cancel() {
      cleanup();
    },
  });

  return new Response(stream, {
    headers: {
      "Content-Type": "text/event-stream; charset=utf-8",
      "Cache-Control": "no-cache, no-store, no-transform",
      Connection: "keep-alive",
      "X-Accel-Buffering": "no",
    },
  });
}
