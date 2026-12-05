import { randomUUID } from "node:crypto";
import { ME_ID } from "../db.ts";
import { HttpError, RawResponse, type Route } from "../router.ts";

/**
 * 사진 업로드 mock (백엔드 media 모듈과 같은 계약 · 오류 코드).
 * 발급(presigned) → 브라우저가 저장소에 PUT → 확인(confirm). R2 대신 이 mock 서버 메모리에 저장합니다.
 * 저장소 주소는 같은 출처의 /api/v1/mock-storage/{key}라 next.config rewrites로 이 서버에 옵니다.
 * 용도(purpose) FEED · MESSAGE · SAVED_PLACE(저장 장소 사진, #292) · PROFILE_IMAGE(프로필 사진, 공개 저장소, #459): 채팅 사진(MESSAGE)은 공개 주소가 없어 확인 응답의 url이 null이고,
 * 대화방 사진 주소(/conversations/{id}/messages/{messageId}/image)가 참여자 확인 뒤 저장소로 302 보냅니다(백엔드는 서명된 주소).
 */

const ALLOWED = new Map([
  ["image/jpeg", "jpg"],
  ["image/png", "png"],
  ["image/webp", "webp"],
]);
const MAX_SIZE_BYTES = 10 * 1024 * 1024;
const STORAGE = "/api/v1/mock-storage";

type MediaStatus = "PENDING" | "UPLOADED" | "FAILED";
type MediaPurpose = "FEED" | "MESSAGE" | "GROUP_IMAGE" | "SAVED_PLACE" | "PROFILE_IMAGE";

interface MockMedia {
  id: number;
  ownerId: string;
  key: string;
  contentType: string;
  sizeBytes: number;
  status: MediaStatus;
  purpose: MediaPurpose;
  url: string | null;
}

/** 용도별 파일 이름 앞부분 (백엔드 MediaPurpose.keyPrefix와 같은 뜻, mock 저장소 경로에 /가 들어가지 않게 -로 이음) */
const KEY_PREFIX: Record<MediaPurpose, string> = {
  FEED: "feeds",
  MESSAGE: "messages",
  GROUP_IMAGE: "group-images",
  SAVED_PLACE: "saved-places",
  PROFILE_IMAGE: "profiles",
};

const media = new Map<number, MockMedia>();
/** 저장소에 올라간 파일 (key → 내용) */
const objects = new Map<string, { contentType: string; bytes: Buffer }>();
let seq = 0;

const json = (status: number, data: unknown) =>
  new RawResponse(status, { "Content-Type": "application/json; charset=utf-8" }, JSON.stringify(data));

/**
 * 게시물에 연결할 사진 확인 (백엔드 MediaAttachmentService와 같은 순서).
 * 1. 하나라도 없으면 404 → 2. 모든 사진의 주인 확인(404) → 3. 상태(실패 409, 확인 전 400)
 * 소유자 확인을 모두 끝낸 뒤 상태를 봐야 남의 사진이 섞였는지 응답 차이로 드러나지 않음
 */
export function attachablePhotoUrls(ownerId: string, ids: number[]): string[] {
  const found = ids.map((id) => media.get(id));
  if (found.some((m) => !m)) throw new HttpError(404, "MEDIA_NOT_FOUND", "사진을 찾을 수 없어요.");
  const photos = found as MockMedia[];
  if (photos.some((m) => m.ownerId !== ownerId)) throw new HttpError(404, "MEDIA_NOT_FOUND", "사진을 찾을 수 없어요.");
  if (photos.some((m) => m.status === "FAILED")) throw new HttpError(409, "MEDIA_UPLOAD_FAILED", "실패한 업로드예요. 사진을 새로 올려 주세요.");
  if (photos.some((m) => m.status !== "UPLOADED")) throw new HttpError(400, "MEDIA_NOT_UPLOADED", "사진 업로드가 끝나지 않았어요. 다시 올려 주세요.");
  if (photos.some((m) => m.purpose !== "FEED")) throw purposeMismatch();
  return photos.map((m) => m.url as string);
}

const purposeMismatch = () => new HttpError(400, "MEDIA_PURPOSE_MISMATCH", "이 사진은 여기에 쓸 수 없어요. 사진을 다시 올려 주세요.");

/** 메시지에 붙일 사진 확인 (백엔드 ensureAttachableToMessage): 위와 같은 순서 + 채팅용(MESSAGE)만 */
export function ensureMessagePhoto(ownerId: string, id: number, purpose: MediaPurpose = "MESSAGE"): void {
  const m = media.get(id);
  if (!m || m.ownerId !== ownerId) throw new HttpError(404, "MEDIA_NOT_FOUND", "사진을 찾을 수 없어요.");
  if (m.status === "FAILED") throw new HttpError(409, "MEDIA_UPLOAD_FAILED", "실패한 업로드예요. 사진을 새로 올려 주세요.");
  if (m.status !== "UPLOADED") throw new HttpError(400, "MEDIA_NOT_UPLOADED", "사진 업로드가 끝나지 않았어요. 다시 올려 주세요.");
  if (m.purpose !== purpose) throw purposeMismatch();
}

/**
 * 저장 장소에 붙일 사진 확인 (백엔드 ensureAttachableToSavedPlace): 위와 같은 순서 + 저장 장소용(SAVED_PLACE)만.
 * 통과하면 보여 줄 주소(백엔드는 서명된 주소)를 돌려줍니다.
 */
export function ensureSavedPlacePhoto(ownerId: string, id: number): string {
  const m = media.get(id);
  if (!m || m.ownerId !== ownerId) throw new HttpError(404, "MEDIA_NOT_FOUND", "사진을 찾을 수 없어요.");
  if (m.status === "FAILED") throw new HttpError(409, "MEDIA_UPLOAD_FAILED", "실패한 업로드예요. 사진을 새로 올려 주세요.");
  if (m.status !== "UPLOADED") throw new HttpError(400, "MEDIA_NOT_UPLOADED", "사진 업로드가 끝나지 않았어요. 다시 올려 주세요.");
  if (m.purpose !== "SAVED_PLACE") throw purposeMismatch();
  return `${STORAGE}/${m.key}`;
}

/**
 * 프로필에 붙일 사진 확인 (백엔드 ensureAttachableToProfileImage, #459): 위와 같은 순서 + 프로필 사진(PROFILE_IMAGE)만.
 * 통과하면 공개 주소를 돌려줍니다.
 */
export function ensureProfilePhoto(ownerId: string, id: number): string {
  const m = media.get(id);
  if (!m || m.ownerId !== ownerId) throw new HttpError(404, "MEDIA_NOT_FOUND", "사진을 찾을 수 없어요.");
  if (m.status === "FAILED") throw new HttpError(409, "MEDIA_UPLOAD_FAILED", "실패한 업로드예요. 사진을 새로 올려 주세요.");
  if (m.status !== "UPLOADED") throw new HttpError(400, "MEDIA_NOT_UPLOADED", "사진 업로드가 끝나지 않았어요. 다시 올려 주세요.");
  if (m.purpose !== "PROFILE_IMAGE") throw purposeMismatch();
  return m.url as string;
}

/** 저장 장소 사진 기록과 저장소 파일 삭제 (백엔드 deleteSavedPlacePhoto). 연결은 부르는 쪽이 먼저 지웁니다 */
export function deleteSavedPlaceMedia(id: number): void {
  const m = media.get(id);
  if (!m) return;
  media.delete(id);
  objects.delete(m.key);
}

/** 비공개 사진(채팅 · 그룹 대표 사진)의 저장소 주소 (백엔드는 여기서 몇 분짜리 서명된 주소를 만듦). 없으면 null */
export function privatePhotoPath(id: number): string | null {
  const m = media.get(id);
  return m && (m.purpose === "MESSAGE" || m.purpose === "GROUP_IMAGE") && m.status === "UPLOADED" ? `${STORAGE}/${m.key}` : null;
}

export const mediaRoutes: Route[] = [
  {
    method: "POST",
    path: "/api/v1/media/presigned",
    handler: ({ body }) => {
      const contentType = String(body?.contentType ?? "").toLowerCase();
      const purposeRaw = body?.purpose == null || body.purpose === "" ? "FEED" : String(body.purpose).trim().toUpperCase();
      if (!(purposeRaw in KEY_PREFIX)) {
        throw new HttpError(400, "INVALID_INPUT", "입력값을 확인해 주세요.");
      }
      const purpose = purposeRaw as MediaPurpose;
      const sizeBytes = Number(body?.sizeBytes);
      const ext = ALLOWED.get(contentType);
      if (!ext) throw new HttpError(400, "MEDIA_TYPE_NOT_ALLOWED", "jpg, png, webp 사진만 올릴 수 있어요.");
      if (!Number.isInteger(sizeBytes) || sizeBytes <= 0 || sizeBytes > MAX_SIZE_BYTES) {
        throw new HttpError(400, "MEDIA_TOO_LARGE", "사진은 10MB까지 올릴 수 있어요.");
      }
      const id = ++seq;
      const key = `${KEY_PREFIX[purpose]}-${randomUUID()}.${ext}`;
      media.set(id, { id, ownerId: ME_ID, key, contentType, sizeBytes, status: "PENDING", purpose, url: null });
      // 백엔드처럼 201과 함께, 서명에 들어가는 헤더를 그대로 붙여 보내라고 알려 줌
      return json(201, {
        mediaId: id,
        uploadUrl: `${STORAGE}/${key}`,
        uploadHeaders: { "Content-Type": contentType, "Content-Length": String(sizeBytes), "If-None-Match": "*" },
      });
    },
  },
  {
    method: "PUT",
    path: "/api/v1/mock-storage/:key",
    handler: ({ params, body, headers }) => {
      // R2처럼 같은 key에 다시 올리면 412 (If-None-Match: *)
      if (objects.has(params.key)) return new RawResponse(412, {}, "");
      if (!Buffer.isBuffer(body)) return new RawResponse(400, {}, "");
      objects.set(params.key, { contentType: String(headers["content-type"] ?? ""), bytes: body });
      return new RawResponse(200, {}, "");
    },
  },
  {
    method: "GET",
    path: "/api/v1/mock-storage/:key",
    handler: ({ params }) => {
      const object = objects.get(params.key);
      if (!object) return new RawResponse(404, {}, "");
      return new RawResponse(200, { "Content-Type": object.contentType, "Cache-Control": "public, max-age=31536000" }, object.bytes);
    },
  },
  {
    method: "POST",
    path: "/api/v1/media/:id/confirm",
    handler: ({ params }) => {
      const m = media.get(Number(params.id));
      if (!m || m.ownerId !== ME_ID) throw new HttpError(404, "MEDIA_NOT_FOUND", "사진을 찾을 수 없어요.");
      if (m.status === "FAILED") throw new HttpError(409, "MEDIA_UPLOAD_FAILED", "실패한 업로드예요. 사진을 새로 올려 주세요.");
      if (m.status === "PENDING") {
        const object = objects.get(m.key);
        if (!object) throw new HttpError(400, "MEDIA_NOT_UPLOADED", "사진 업로드가 끝나지 않았어요. 다시 올려 주세요.");
        if (object.bytes.length !== m.sizeBytes || object.contentType.toLowerCase() !== m.contentType) {
          m.status = "FAILED";
          throw new HttpError(400, "MEDIA_FILE_MISMATCH", "올린 파일이 요청한 형식이나 크기와 달라요. 다시 올려 주세요.");
        }
        m.status = "UPLOADED";
        // 채팅 · 그룹 대표 사진은 공개 주소가 없음 (볼 때마다 대화방 사진 주소를 거침). 프로필 사진은 공개 저장소라 주소가 있음
        m.url = m.purpose === "FEED" || m.purpose === "PROFILE_IMAGE" ? `${STORAGE}/${m.key}` : null;
      }
      return { mediaId: m.id, url: m.url, contentType: m.contentType, sizeBytes: m.sizeBytes };
    },
  },
];
