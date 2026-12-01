import { randomBytes, randomUUID, timingSafeEqual } from "node:crypto";
import {
  ADMIN_PLACE_MEDIA_ID_MAX,
  ADMIN_PLACE_PHOTO_MAX_BYTES,
  ADMIN_PLACE_PHOTO_MIME_TYPES,
  isAdminPlaceMediaId,
  type AdminPlacePhotoMimeType,
} from "../../src/app/(admin)/admin/places/_lib/models.ts";
import { HttpError } from "../router.ts";

const MAX_ID = BigInt(ADMIN_PLACE_MEDIA_ID_MAX);

export interface AdminPlaceMediaRecord {
  id: string;
  bytes: Buffer;
  contentType: AdminPlacePhotoMimeType;
  legacyOwner?: string;
}

const images = new Map<string, AdminPlaceMediaRecord>();
interface AdminMediaTicket {
  owner: string;
  contentType: AdminPlacePhotoMimeType;
  sizeBytes: number;
  token: string;
  expiresAt: number;
  imageId: string;
  status: "PENDING" | "UPLOADED" | "FAILED";
  bytes?: Buffer;
}
const tickets = new Map<string, AdminMediaTicket>();
let nextMediaId = 1n;

export function resetAdminPlaceMedia() {
  images.clear();
  tickets.clear();
  nextMediaId = 1n;
}

export function adminPlaceMedia(id: string): AdminPlaceMediaRecord | undefined {
  return images.get(id);
}

function sniffAdminPlaceImage(bytes: Buffer): AdminPlacePhotoMimeType | null {
  if (bytes.length >= 3 && bytes[0] === 0xff && bytes[1] === 0xd8 && bytes[2] === 0xff) return "image/jpeg";
  if (bytes.length >= 8 && bytes.subarray(0, 8).equals(Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]))) return "image/png";
  if (bytes.length >= 12 && bytes.subarray(0, 4).toString("ascii") === "RIFF" && bytes.subarray(8, 12).toString("ascii") === "WEBP") return "image/webp";
  return null;
}

export function adminPlaceMediaUrl(id: string) {
  return `/api/v1/admin/places/mock-media/${id}`;
}

export function saveAdminPlaceMedia(bytes: Buffer, declaredType: string, owner: string): AdminPlaceMediaRecord {
  if (bytes.length === 0) throw new Error("EMPTY");
  if (bytes.length > ADMIN_PLACE_PHOTO_MAX_BYTES) throw new Error("TOO_LARGE");
  const sniffed = sniffAdminPlaceImage(bytes);
  const declared = declaredType.split(";")[0]?.trim().toLowerCase();
  if (!sniffed || sniffed !== declared) throw new Error("TYPE");
  const record = { id: randomUUID(), bytes, contentType: sniffed, legacyOwner: owner };
  images.set(record.id, record);
  return record;
}

export function issueAdminPlaceMedia(owner: string, contentType: string, sizeBytes: bigint) {
  const normalizedType = contentType.trim().toLowerCase();
  const mime = ADMIN_PLACE_PHOTO_MIME_TYPES.find((type) => type === normalizedType);
  if (!mime) {
    throw new HttpError(400, "MEDIA_TYPE_NOT_ALLOWED", "JPEG, PNG, WEBP 사진만 올릴 수 있어요.");
  }
  if (sizeBytes < 1n || sizeBytes > ADMIN_PLACE_PHOTO_MAX_BYTES) {
    throw new HttpError(400, "MEDIA_TOO_LARGE", "사진은 10MB까지 올릴 수 있어요.");
  }
  if (nextMediaId > MAX_ID) throw new HttpError(503, "MEDIA_STORAGE_UNAVAILABLE", "사진을 올릴 수 없어요.");
  const mediaId = String(nextMediaId++);
  const token = randomBytes(32).toString("base64url");
  tickets.set(mediaId, {
    owner, contentType: mime, sizeBytes: Number(sizeBytes), token, expiresAt: Date.now() + 5 * 60_000,
    imageId: randomUUID(), status: "PENDING",
  });
  return {
    mediaId, uploadUrl: `/api/v1/admin/media/${mediaId}/upload?token=${token}`,
    uploadHeaders: { "Content-Type": mime, "If-None-Match": "*" },
  };
}

interface PutRequest { mediaId: string; token: string; contentType: string; ifNoneMatch: string }

function writableTicket({ mediaId, token, contentType, ifNoneMatch }: PutRequest) {
  const ticket = isAdminPlaceMediaId(mediaId) ? tickets.get(mediaId) : undefined;
  if (!ticket || Date.now() >= ticket.expiresAt || contentType !== ticket.contentType || ifNoneMatch !== "*"
      || !/^[A-Za-z0-9_-]{43}$/.test(token) || !timingSafeEqual(Buffer.from(token), Buffer.from(ticket.token))) {
    throw new HttpError(403, "MEDIA_PUT_FAILED", "업로드 조건을 확인해 주세요.");
  }
  if (ticket.bytes || ticket.status !== "PENDING") throw new HttpError(412, "MEDIA_PUT_FAILED", "이미 업로드한 사진이에요.");
  return ticket;
}

export function adminPlacePutSize(request: PutRequest) {
  return writableTicket(request).sizeBytes;
}

export function putAdminPlaceMedia(request: PutRequest, bytes: Buffer) {
  const ticket = writableTicket(request);
  if (bytes.length !== ticket.sizeBytes) {
    throw new HttpError(400, "MEDIA_FILE_MISMATCH", "올린 파일의 형식 또는 크기가 달라요.");
  }
  ticket.bytes = bytes;
}

function ownedTicket(owner: string | undefined, mediaId: unknown) {
  if (!isAdminPlaceMediaId(mediaId)) throw new HttpError(400, "INVALID_INPUT", "사진 ID를 확인해 주세요.");
  const ticket = tickets.get(mediaId);
  if (!ticket || ticket.owner !== owner) throw new HttpError(404, "MEDIA_NOT_FOUND", "사진을 찾을 수 없어요.");
  if (ticket.status === "FAILED") throw new HttpError(409, "MEDIA_UPLOAD_FAILED", "사진을 새로 올려 주세요.");
  return { mediaId, ticket };
}

function notUploaded(): never {
  throw new HttpError(400, "MEDIA_NOT_UPLOADED", "사진 업로드가 끝나지 않았어요.");
}

export function confirmAdminPlaceMedia(owner: string | undefined, id: string) {
  const { mediaId, ticket } = ownedTicket(owner, id);
  if (ticket.status === "PENDING") {
    const bytes = ticket.bytes;
    if (!bytes) notUploaded();
    delete ticket.bytes;
    if (bytes.length !== ticket.sizeBytes || !validImageContainer(bytes, ticket.contentType)) {
      ticket.status = "FAILED";
      throw new HttpError(400, "MEDIA_FILE_MISMATCH", "올린 파일의 형식 또는 크기가 달라요.");
    }
    images.set(ticket.imageId, { id: ticket.imageId, bytes, contentType: ticket.contentType });
    ticket.status = "UPLOADED";
  }
  return { mediaId, url: adminPlaceMediaUrl(ticket.imageId), contentType: ticket.contentType, sizeBytes: ticket.sizeBytes };
}

export function confirmedAdminPlaceMedia(owner: string | undefined, id: unknown) {
  const { mediaId, ticket } = ownedTicket(owner, id);
  if (ticket.status !== "UPLOADED") notUploaded();
  return { imageMediaId: mediaId, imageUrl: adminPlaceMediaUrl(ticket.imageId) };
}

function startsAt(bytes: Buffer, offset: number, hex: string) {
  const pattern = Buffer.from(hex, "hex");
  return bytes.subarray(offset, offset + pattern.length).equals(pattern);
}

// Same bounded container checks as the backend ImageFileSignature.
function validImageContainer(bytes: Buffer, mime: AdminPlacePhotoMimeType) {
  const size = bytes.length;
  switch (mime) {
    case "image/jpeg":
      return size >= 8 && startsAt(bytes, 0, "ffd8ff") && bytes[3] !== 0 && bytes[3] !== 0xd9
        && startsAt(bytes, size - 2, "ffd9");
    case "image/png":
      return size >= 57 && startsAt(bytes, 0, "89504e470d0a1a0a0000000d49484452")
        && bytes.readInt32BE(16) > 0 && bytes.readInt32BE(20) > 0
        && startsAt(bytes, size - 12, "0000000049454e44ae426082");
    case "image/webp": {
      if (size < 20 || !startsAt(bytes, 0, "52494646") || !startsAt(bytes, 8, "57454250")
          || bytes.readUInt32LE(4) + 8 !== size) return false;
      const chunk = bytes.readUInt32LE(16);
      if (20 + chunk + (chunk & 1) > size) return false;
      switch (bytes.toString("latin1", 12, 16)) {
        case "VP8 ": return chunk >= 10 && startsAt(bytes, 23, "9d012a");
        case "VP8L": return chunk >= 5 && startsAt(bytes, 20, "2f");
        case "VP8X": return chunk === 10 && size >= 38;
        default: return false;
      }
    }
  }
}
