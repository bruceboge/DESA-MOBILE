import { randomUUID } from "crypto";
import {
  getNairobiDate,
  getNairobiTime,
  isValidEmail,
  isValidName,
  isValidPhone,
  isValidRegNumber,
  normalizeInputText,
} from "@/lib/antiSpam";
import {
  addGalleryPhoto,
  addNewsEvent,
  findMemberByRegistration,
  savePortalRecord,
} from "@/lib/dataStore";
import {
  checkIdempotency,
  recordMobileAuditEvent,
  storeIdempotencyResult,
  verifyMobileBearerSession,
} from "@/lib/mobileAuth";
import { queryMobileRecords } from "@/lib/mobileDataStore";
import { toMobileRecordDto } from "@/lib/mobileDto";
import { mobileError, mobileOk } from "@/lib/mobileResponses";
import {
  isRecordGroup,
  isSafeImageReference,
  isSafeQueryToken,
  RECORD_GROUPS,
} from "@/lib/mobileValidation";

export const dynamic = "force-dynamic";

export async function GET(request: Request) {
  const auth = await verifyMobileBearerSession(request);
  if (!auth.ok) return auth.response;

  try {
    const { searchParams } = new URL(request.url);
    const group = searchParams.get("group") || searchParams.get("type") || "members";
    const page = Number(searchParams.get("page") || "0");
    const limit = Math.min(Math.max(Number(searchParams.get("limit") || "25"), 1), 100);
    const search = (searchParams.get("q") || "").trim();
    const statusFilter = (searchParams.get("status") || "").trim();
    const departmentFilter = (searchParams.get("department") || "").trim();
    const sortParam = searchParams.get("sort") || "newest";

    if (
      !isRecordGroup(group) ||
      !Number.isSafeInteger(page) ||
      page < 0 ||
      page > 10000 ||
      !Number.isSafeInteger(limit) ||
      !isSafeQueryToken(search) ||
      !isSafeQueryToken(statusFilter, 60) ||
      !isSafeQueryToken(departmentFilter, 100) ||
      !["newest", "oldest", "updated_desc"].includes(sortParam)
    ) {
      return mobileError("VALIDATION_FAILED", "Invalid query parameters.", 400);
    }

    const result = await queryMobileRecords({
      recordTypes:
        group === "trash"
          ? [
              "membership",
              "registration",
              "contact",
              "gala",
              "roll_call",
              "meeting",
              "article",
              "news",
              "gallery",
            ]
          : RECORD_GROUPS[group],
      limit,
      offset: page * limit,
      search,
      statusFilter,
      departmentFilter,
      sort: sortParam as "newest" | "oldest" | "updated_desc",
      includeTrashed: group === "trash",
    });

    return mobileOk({
      items: result.records.map(toMobileRecordDto),
      pagination: {
        page,
        limit,
        total: result.total,
        hasMore: (page + 1) * limit < result.total,
      },
    });
  } catch {
    return mobileError("SERVICE_UNAVAILABLE", "Could not load records.", 503);
  }
}

export async function POST(request: Request) {
  const auth = await verifyMobileBearerSession(request);
  if (!auth.ok) return auth.response;

  try {
    const rawBody = await request.text();
    if (rawBody.length > 200 * 1024) {
      return mobileError("PAYLOAD_TOO_LARGE", "Request body is too large.", 413);
    }

    const idempotencyKey = request.headers.get("idempotency-key");
    const idem = await checkIdempotency(
      auth.session,
      "POST:/api/v1/mobile/admin/records",
      idempotencyKey,
      rawBody
    );
    if ("conflict" in idem) {
      return mobileError(
        "CONFLICT",
        "Idempotency-Key was reused with a different request payload.",
        409
      );
    }
    if (idem.hit) {
      return mobileOk(idem.responseBody, idem.statusCode);
    }

    const body = JSON.parse(rawBody || "{}") as Record<string, unknown>;
    const action = body.action;

    if (action === "createMember") {
      const fullName = typeof body.fullName === "string" ? body.fullName.trim() : "";
      const regNumber = typeof body.regNumber === "string" ? body.regNumber.trim().toUpperCase() : "";
      const email = typeof body.email === "string" ? body.email.trim().toLowerCase() : "";
      const phone = typeof body.phone === "string" ? body.phone.trim() : "";
      const department = typeof body.department === "string" ? body.department.trim() : "";
      const yearOfStudy = typeof body.yearOfStudy === "string" ? body.yearOfStudy.trim() : "";
      const interest = typeof body.interest === "string" ? body.interest.trim() : "";
      const memberId = typeof body.memberId === "string" ? body.memberId.trim() : "";

      const nameCheck = isValidName(fullName);
      const regCheck = isValidRegNumber(regNumber);
      const emailCheck = isValidEmail(email);
      const phoneCheck = isValidPhone(phone);
      if (!nameCheck.valid || !regCheck.valid || !emailCheck.valid || !phoneCheck.valid) {
        return mobileError(
          "VALIDATION_FAILED",
          nameCheck.reason || regCheck.reason || emailCheck.reason || phoneCheck.reason || "Invalid member details.",
          400
        );
      }
      if (!department || department.length > 100 || !yearOfStudy || yearOfStudy.length > 30 || interest.length > 1000 || memberId.length > 50) {
        return mobileError("VALIDATION_FAILED", "Department, year, or interest fields are invalid.", 400);
      }

      const existing = await findMemberByRegistration(regNumber);
      if (existing) {
        return mobileError("CONFLICT", "A member with this registration number already exists.", 409);
      }

      const recordId = `membership-${randomUUID()}`;
      const memberData = {
        memberId: normalizeInputText(memberId),
        registrationDate: getNairobiDate(),
        timestamp: getNairobiTime(),
        fullName: normalizeInputText(fullName),
        regNumber,
        email,
        phone: phone || "Not provided",
        department: normalizeInputText(department),
        yearOfStudy: normalizeInputText(yearOfStudy),
        interest: normalizeInputText(interest || "General Engineering"),
        contribution: "Ksh 200 / yr",
        membershipStatus: "Active",
        paymentStatus: "Unpaid",
        status: "Active Registered Member",
      };

      await recordMobileAuditEvent(auth.session, "mobile.record.create", "membership", recordId);
      await savePortalRecord("membership", recordId, memberData);

      const now = new Date().toISOString();
      const dto = toMobileRecordDto({
        id: recordId,
        recordType: "membership",
        data: memberData,
        createdAt: now,
        updatedAt: now,
      });

      await storeIdempotencyResult(
        auth.session,
        "POST:/api/v1/mobile/admin/records",
        idem.key,
        idem.requestHash,
        201,
        { record: dto }
      );
      return mobileOk({ record: dto }, 201);
    }

    if (action === "createNews") {
      const title = typeof body.title === "string" ? body.title.trim() : "";
      const content = typeof body.content === "string" ? body.content.trim() : "";
      const excerpt = typeof body.excerpt === "string" ? body.excerpt.trim() : "";
      const type = body.type === "news" ? "news" : "event";
      const eventDate = typeof body.eventDate === "string" ? body.eventDate.trim() : "";
      const location = typeof body.location === "string" ? body.location.trim() : "";
      const coverImage = typeof body.coverImage === "string" ? body.coverImage.trim() : "";

      if (
        !title ||
        title.length > 200 ||
        !content ||
        content.length > 45000 ||
        excerpt.length > 2000 ||
        eventDate.length > 40 ||
        location.length > 200 ||
        (coverImage && !isSafeImageReference(coverImage, true))
      ) {
        return mobileError("VALIDATION_FAILED", "Title, content, and valid metadata are required.", 400);
      }

      const item = await addNewsEvent({
        title: normalizeInputText(title),
        slug: title.toLowerCase().replace(/[^a-z0-9]+/g, "-").replace(/(^-|-$)/g, ""),
        date: getNairobiDate(),
        excerpt: normalizeInputText(excerpt || title),
        content: normalizeInputText(content),
        type,
        eventDate: eventDate || undefined,
        location: normalizeInputText(location || "DeKUT Main Campus, Nyeri"),
        coverImage: coverImage || "/images/hero-concept.jpg",
      });

      await recordMobileAuditEvent(auth.session, "mobile.news.create", "news", item.id);
      const now = new Date().toISOString();
      const dto = toMobileRecordDto({
        id: item.id,
        recordType: "news",
        data: item as unknown as Record<string, unknown>,
        createdAt: now,
        updatedAt: now,
      });

      await storeIdempotencyResult(
        auth.session,
        "POST:/api/v1/mobile/admin/records",
        idem.key,
        idem.requestHash,
        201,
        { record: dto }
      );
      return mobileOk({ record: dto }, 201);
    }

    if (action === "createGalleryPhoto") {
      const title = typeof body.title === "string" ? body.title.trim() : "";
      const image = typeof body.image === "string" ? body.image.trim() : "";
      const category = typeof body.category === "string" ? body.category.trim() : "";
      const department = typeof body.department === "string" ? body.department.trim() : "";
      const location = typeof body.location === "string" ? body.location.trim() : "";
      const description = typeof body.description === "string" ? body.description.trim() : "";

      if (
        !title ||
        title.length > 200 ||
        !image ||
        !isSafeImageReference(image, true) ||
        category.length > 100 ||
        department.length > 100 ||
        location.length > 200 ||
        description.length > 5000
      ) {
        return mobileError("VALIDATION_FAILED", "Valid title and image URL are required.", 400);
      }

      const photo = await addGalleryPhoto({
        title: normalizeInputText(title),
        category: normalizeInputText(category || "Campus Events & Socials"),
        department: normalizeInputText(department || "School of Engineering"),
        location: normalizeInputText(location || "DeKUT Main Campus"),
        date: new Date().toLocaleDateString("en-GB", { month: "short", year: "numeric" }),
        description: normalizeInputText(description),
        image,
      });

      await recordMobileAuditEvent(auth.session, "mobile.gallery.create", "gallery", photo.id);
      const now = new Date().toISOString();
      const dto = toMobileRecordDto({
        id: photo.id,
        recordType: "gallery",
        data: photo as unknown as Record<string, unknown>,
        createdAt: now,
        updatedAt: now,
      });

      await storeIdempotencyResult(
        auth.session,
        "POST:/api/v1/mobile/admin/records",
        idem.key,
        idem.requestHash,
        201,
        { record: dto }
      );
      return mobileOk({ record: dto }, 201);
    }

    return mobileError("VALIDATION_FAILED", "Unsupported record creation action.", 400);
  } catch (err) {
    if (err instanceof Error && err.message.includes("already exists")) {
      return mobileError("CONFLICT", "Record conflicts with an existing unique identifier.", 409);
    }
    return mobileError("INTERNAL_ERROR", "Could not create record.", 500);
  }
}
