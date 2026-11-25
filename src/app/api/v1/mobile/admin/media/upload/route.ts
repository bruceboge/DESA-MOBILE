import { randomUUID } from "crypto";
import { checkRateLimit, getClientIp } from "@/lib/antiSpam";
import { getSupabaseAdmin, isSupabaseConfigured } from "@/lib/supabaseAdmin";
import { recordMobileAuditEvent, verifyMobileBearerSession } from "@/lib/mobileAuth";
import { mobileError, mobileOk } from "@/lib/mobileResponses";

export const dynamic = "force-dynamic";

const MAX_FILE_SIZE_BYTES = 4.5 * 1024 * 1024;
const MIME_EXTENSIONS: Record<string, string> = {
  "image/webp": "webp",
  "image/jpeg": "jpg",
  "image/png": "png",
};

function hasValidSignature(bytes: Uint8Array, mime: string): boolean {
  if (mime === "image/webp") {
    return (
      bytes.length >= 12 &&
      String.fromCharCode(...bytes.slice(0, 4)) === "RIFF" &&
      String.fromCharCode(...bytes.slice(8, 12)) === "WEBP"
    );
  }
  if (mime === "image/jpeg") {
    return bytes.length >= 3 && bytes[0] === 0xff && bytes[1] === 0xd8 && bytes[2] === 0xff;
  }
  if (mime === "image/png") {
    return (
      bytes.length >= 8 &&
      bytes[0] === 0x89 &&
      bytes[1] === 0x50 &&
      bytes[2] === 0x4e &&
      bytes[3] === 0x47 &&
      bytes[4] === 0x0d &&
      bytes[5] === 0x0a &&
      bytes[6] === 0x1a &&
      bytes[7] === 0x0a
    );
  }
  return false;
}

export async function POST(request: Request) {
  const auth = await verifyMobileBearerSession(request);
  if (!auth.ok) return auth.response;

  try {
    const contentLength = Number(request.headers.get("content-length") || 0);
    if (contentLength > MAX_FILE_SIZE_BYTES + 100 * 1024) {
      return mobileError("PAYLOAD_TOO_LARGE", "Image must be 4.5 MB or smaller.", 413);
    }

    const rateCheck = checkRateLimit(
      getClientIp(request),
      "mobile-admin-image-upload",
      20,
      60,
      auth.session.userId,
      20
    );
    if (!rateCheck.allowed) {
      return mobileError(
        "RATE_LIMITED",
        rateCheck.reason || "Upload limit reached. Please try again later.",
        429,
        { "Retry-After": String(rateCheck.retryAfter || 60) }
      );
    }

    const form = await request.formData();
    const file = form.get("file");
    if (!(file instanceof File) || file.size === 0) {
      return mobileError("VALIDATION_FAILED", "Select an image file to upload.", 400);
    }
    if (file.size > MAX_FILE_SIZE_BYTES) {
      return mobileError("PAYLOAD_TOO_LARGE", "Image must be 4.5 MB or smaller.", 413);
    }
    if (!Object.hasOwn(MIME_EXTENSIONS, file.type)) {
      return mobileError(
        "UNSUPPORTED_MEDIA_TYPE",
        "Only WebP, JPEG, and PNG images are accepted.",
        415
      );
    }

    const bytes = new Uint8Array(await file.arrayBuffer());
    if (!hasValidSignature(bytes, file.type)) {
      return mobileError(
        "UNSUPPORTED_MEDIA_TYPE",
        "Image content does not match its declared file type.",
        415
      );
    }

    if (!isSupabaseConfigured()) {
      return mobileError(
        "SERVICE_UNAVAILABLE",
        "Media storage is not configured in this environment.",
        503
      );
    }

    const pathname = `uploads/${randomUUID()}.${MIME_EXTENSIONS[file.type]}`;
    await recordMobileAuditEvent(auth.session, "mobile.media.upload", "admin_upload", pathname);

    const { error } = await getSupabaseAdmin()
      .storage
      .from("desa-media")
      .upload(pathname, bytes, {
        contentType: file.type,
        cacheControl: "31536000",
        upsert: false,
      });

    if (error) {
      return mobileError("SERVICE_UNAVAILABLE", "Could not store uploaded image.", 503);
    }

    const { data } = getSupabaseAdmin().storage.from("desa-media").getPublicUrl(pathname);
    return mobileOk({
      url: data.publicUrl,
      pathname,
      mimeType: file.type,
      sizeBytes: file.size,
    });
  } catch {
    return mobileError("INTERNAL_ERROR", "Could not process image upload.", 500);
  }
}
