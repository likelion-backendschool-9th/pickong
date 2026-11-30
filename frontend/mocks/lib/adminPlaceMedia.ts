import { randomUUID } from "node:crypto";
import { HttpError } from "../router.ts";

const MAX_BYTES = 10 * 1024 * 1024;

export interface AdminPlaceMediaRecord {
  id: string;
  bytes: Buffer;
  contentType: "image/jpeg" | "image/png" | "image/webp";
}

const images = new Map<string, AdminPlaceMediaRecord>();
interface AdminMediaTicket { contentType: string; sizeBytes: number; expiresAt: number; image?: AdminPlaceMediaRecord; confirmed?: boolean; failed?: boolean }
const tickets = new Map<string, AdminMediaTicket>();

export function resetAdminPlaceMedia() {
  images.clear();
  tickets.clear();
}

export function adminPlaceMedia(id: string): AdminPlaceMediaRecord | undefined {
  return images.get(id);
}

export function sniffAdminPlaceImage(bytes: Buffer): AdminPlaceMediaRecord["contentType"] | null {
  if (bytes.length >= 3 && bytes[0] === 0xff && bytes[1] === 0xd8 && bytes[2] === 0xff) return "image/jpeg";
  if (bytes.length >= 8 && bytes.subarray(0, 8).equals(Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]))) return "image/png";
  if (bytes.length >= 12 && bytes.subarray(0, 4).toString("ascii") === "RIFF" && bytes.subarray(8, 12).toString("ascii") === "WEBP") return "image/webp";
  return null;
}

export function adminPlaceMediaUrl(id: string) {
  return `/api/v1/admin/places/mock-media/${id}`;
}

export function saveAdminPlaceMedia(bytes: Buffer, declaredType: string): AdminPlaceMediaRecord {
  if (bytes.length === 0) throw new Error("EMPTY");
  if (bytes.length > MAX_BYTES) throw new Error("TOO_LARGE");
  const sniffed = sniffAdminPlaceImage(bytes);
  const declared = declaredType.split(";")[0]?.trim().toLowerCase();
  if (!sniffed || sniffed !== declared) throw new Error("TYPE");
  const record = { id: randomUUID(), bytes, contentType: sniffed };
  images.set(record.id, record);
  return record;
}

export function issueAdminPlaceMedia(contentType: unknown, sizeBytes: unknown) {
  if (typeof contentType !== "string" || !["image/jpeg", "image/png", "image/webp"].includes(contentType)) {
    throw new HttpError(400, "MEDIA_TYPE_NOT_ALLOWED", "JPEG, PNG, WEBP 사진만 올릴 수 있어요.");
  }
  if (typeof sizeBytes !== "number" || !Number.isSafeInteger(sizeBytes) || sizeBytes < 1 || sizeBytes > MAX_BYTES) {
    throw new HttpError(400, "MEDIA_TOO_LARGE", "사진은 10MB까지 올릴 수 있어요.");
  }
  const mediaId = `mock-${randomUUID()}`;
  tickets.set(mediaId, { contentType, sizeBytes, expiresAt: Date.now() + 5 * 60_000 });
  return {
    mediaId, uploadUrl: `/api/v1/admin/places/mock-media/upload/${mediaId}`,
    uploadHeaders: { "Content-Type": contentType, "If-None-Match": "*" },
  };
}

export function putAdminPlaceMedia(mediaId: string, bytes: Buffer, contentType: string, ifNoneMatch: string) {
  const ticket = mediaTicket(mediaId);
  if (ticket.expiresAt < Date.now() || contentType !== ticket.contentType || ifNoneMatch !== "*") {
    throw new HttpError(403, "MEDIA_PUT_FAILED", "업로드 조건을 확인해 주세요.");
  }
  if (ticket.image || ticket.failed) throw new HttpError(412, "MEDIA_PUT_FAILED", "이미 업로드한 사진이에요.");
  if (bytes.length !== ticket.sizeBytes || sniffAdminPlaceImage(bytes) !== ticket.contentType) {
    ticket.failed = true;
    throw new HttpError(400, "MEDIA_FILE_MISMATCH", "올린 파일의 형식 또는 크기가 달라요.");
  }
  ticket.image = saveAdminPlaceMedia(bytes, contentType);
}

function mediaTicket(mediaId: string) {
  const ticket = tickets.get(mediaId);
  if (!ticket) throw new HttpError(404, "MEDIA_NOT_FOUND", "사진을 찾을 수 없어요.");
  if (ticket.failed) throw new HttpError(409, "MEDIA_UPLOAD_FAILED", "사진을 새로 올려 주세요.");
  return ticket;
}

export function confirmAdminPlaceMedia(mediaId: string) {
  const ticket = mediaTicket(mediaId);
  if (!ticket.image) throw new HttpError(400, "MEDIA_NOT_UPLOADED", "사진 업로드가 끝나지 않았어요.");
  ticket.confirmed = true;
  return { mediaId, url: adminPlaceMediaUrl(ticket.image.id), contentType: ticket.contentType, sizeBytes: ticket.sizeBytes };
}

export function confirmedAdminPlaceMediaUrl(mediaId: string) {
  const ticket = mediaTicket(mediaId);
  if (!ticket.confirmed || !ticket.image) throw new HttpError(400, "MEDIA_NOT_UPLOADED", "사진 업로드가 끝나지 않았어요.");
  return adminPlaceMediaUrl(ticket.image.id);
}
