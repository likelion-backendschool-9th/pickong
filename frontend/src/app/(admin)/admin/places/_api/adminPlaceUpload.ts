import { ApiError } from "@/shared/api/errors";
import { http } from "@/shared/api/http";
import { isAdminPlaceMediaId, isMockAdminPlaceMediaId } from "../_lib/models";
import { findAdminPlaceUpload, type AdminPlaceUploadCache } from "../_lib/uploadCache";
import { validateAdminPlacePhoto } from "../_lib/validation";
import type { AdminMediaConfirmationDto, AdminMediaTicketDto } from "./dto";

export type AdminPlaceUploadStage = "presign" | "put" | "confirm";

const MOCK_PUT_PREFIX = "/api/v1/admin/places/mock-media/upload/";

function invalidTicket() {
  return new ApiError(502, "MEDIA_INVALID_RESPONSE", "사진 업로드 응답을 확인하지 못했어요.");
}

function isHttpsUrl(value: string) {
  try {
    const url = new URL(value);
    return url.protocol === "https:" && !url.username && !url.password;
  } catch {
    return false;
  }
}

function requestHeaders(ticket: AdminMediaTicketDto, contentType: string) {
  if (!ticket || typeof ticket.mediaId !== "string" || typeof ticket.uploadUrl !== "string") throw invalidTicket();
  const validUrl = isMockAdminPlaceMediaId(ticket.mediaId)
    ? ticket.uploadUrl === MOCK_PUT_PREFIX + ticket.mediaId
    : isHttpsUrl(ticket.uploadUrl);
  if (!isAdminPlaceMediaId(ticket.mediaId) || !validUrl) throw invalidTicket();
  const fields = Object.entries(ticket.uploadHeaders ?? {});
  if (fields.length !== 2 || fields.some(([key, value]) =>
    typeof value !== "string" || !["content-type", "if-none-match"].includes(key.toLowerCase()),
  )) throw invalidTicket();
  const headers = new Headers(ticket.uploadHeaders);
  if (headers.get("Content-Type") !== contentType || headers.get("If-None-Match") !== "*") throw invalidTicket();
  return headers;
}

function setAside(error: unknown) {
  return error instanceof ApiError && [
    "MEDIA_NOT_UPLOADED", "MEDIA_FILE_MISMATCH", "MEDIA_UPLOAD_FAILED", "MEDIA_NOT_FOUND",
    "UNAUTHORIZED", "FORBIDDEN",
  ].includes(error.code);
}

export function clearInvalidAdminPlaceUpload(cache: AdminPlaceUploadCache, error: unknown) {
  if (setAside(error) || (error instanceof ApiError && error.status === 401)) cache.current = null;
}

/** Keeps only the ID needed to retry confirmation and the confirmed result. */
export async function uploadAdminPlaceImage(
  file: File,
  subject: string,
  cache: AdminPlaceUploadCache,
  onStage: (stage: AdminPlaceUploadStage) => void,
) {
  const validated = validateAdminPlacePhoto(file);
  if (!validated.valid) throw new ApiError(400, "MEDIA_INVALID_FILE", validated.issues[0].message);
  const contentType = file.type.trim().toLowerCase();
  const previous = findAdminPlaceUpload(cache, file, subject);
  if (previous?.confirmed) return previous.confirmed;

  async function confirm(mediaId: string) {
    onStage("confirm");
    try {
      const result = await http.post<AdminMediaConfirmationDto>(`/admin/media/${encodeURIComponent(mediaId)}/confirm`);
      if (!result || result.mediaId !== mediaId || result.contentType !== contentType || result.sizeBytes !== file.size
        || typeof result.url !== "string" || !result.url) throw invalidTicket();
      cache.current = { file, subject, mediaId, confirmed: result };
      return result;
    } catch (error) {
      if (setAside(error)) cache.current = null;
      throw error;
    }
  }

  if (previous) {
    try {
      return await confirm(previous.mediaId);
    } catch (error) {
      // A prior PUT may have failed before storing the object. A new ticket uses a fresh key.
      if (!(error instanceof ApiError && error.code === "MEDIA_NOT_UPLOADED")) throw error;
    }
  }

  onStage("presign");
  const ticket = await http.post<AdminMediaTicketDto>("/admin/media/presigned", { contentType, sizeBytes: file.size });
  const headers = requestHeaders(ticket, contentType);
  if (isMockAdminPlaceMediaId(ticket.mediaId) !== (subject === "mock")) throw invalidTicket();
  cache.current = { file, subject, mediaId: ticket.mediaId };

  onStage("put");
  const response = await fetch(ticket.uploadUrl, {
    method: "PUT", body: file, headers, credentials: "omit", redirect: "error", referrerPolicy: "no-referrer",
  }).catch(() => null);
  if (response?.ok) return confirm(ticket.mediaId);

  // A lost response, upstream error, or 412 can mean the object is already present.
  if (!response || response.status === 412 || response.status >= 500) {
    try {
      return await confirm(ticket.mediaId);
    } catch (error) {
      if (!(error instanceof ApiError && error.code === "MEDIA_NOT_UPLOADED")) throw error;
    }
  } else {
    cache.current = null;
  }
  onStage("put");
  throw new ApiError(response?.status ?? 0, "MEDIA_PUT_FAILED", "사진을 전송하지 못했어요.");
}
