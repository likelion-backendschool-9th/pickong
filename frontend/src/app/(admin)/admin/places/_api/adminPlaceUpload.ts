import { ApiError } from "@/shared/api/errors";
import { http } from "@/shared/api/http";
import { prepareImage } from "@/shared/lib/image";
import { isAdminPlaceMediaId } from "../_lib/models";
import { findAdminPlaceUpload, type AdminPlaceUploadCache } from "../_lib/uploadCache";
import { validateAdminPlacePhoto } from "../_lib/validation";
import type { AdminMediaConfirmationDto, AdminMediaTicketDto } from "./dto";

export type AdminPlaceUploadStage = "presign" | "put" | "confirm";

const ADMIN_UPLOAD_PATH = /^\/api\/v1\/admin\/media\/([1-9][0-9]{0,18})\/upload\?token=[A-Za-z0-9_-]{43}$/;
/**
 * S3 호환 저장소 API 주소(Supabase: https://프로젝트ID.storage.supabase.co/storage/v1/s3, AWS S3: https://s3.지역.amazonaws.com).
 * https, 포트 · 계정 정보 · 쿼리 없이 끝의 / 없이. 백엔드 STORAGE_ENDPOINT와 같은 값
 */
const UPLOAD_ENDPOINT = /^https:\/\/[a-z0-9]([a-z0-9-]*[a-z0-9])?(\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)+(\/[A-Za-z0-9._~-]+)*$/;
/** 엔드포인트 경로 뒤: /버킷/admin-places/UUID.확장자 */
const UPLOAD_OBJECT_PATH = /^\/[a-z0-9][a-z0-9.-]*\/admin-places\/[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}\.(?:jpg|png|webp)$/;

function invalidTicket() {
  return new ApiError(502, "MEDIA_INVALID_RESPONSE", "사진 업로드 응답을 확인하지 못했어요.");
}

function isUploadUrl(value: string, mediaId: string) {
  if (value.startsWith("/")) return ADMIN_UPLOAD_PATH.exec(value)?.[1] === mediaId;
  if (/[\s\\#]/.test(value)) return false;
  let url: URL;
  try {
    url = new URL(value);
  } catch {
    return false;
  }
  if (url.protocol !== "https:" || url.port || url.username || url.password
      || !value.startsWith(`${url.origin}${url.pathname}?`) || !hasValidS3Signature(url.searchParams)) return false;
  const endpoint = process.env.NEXT_PUBLIC_ADMIN_MEDIA_UPLOAD_ENDPOINT;
  if (!endpoint || !UPLOAD_ENDPOINT.test(endpoint)) {
    throw new ApiError(503, "MEDIA_UPLOAD_ORIGIN_UNCONFIGURED", "사진 업로드 주소가 설정되지 않았어요. 관리자에게 문의해 주세요.");
  }
  const base = new URL(endpoint);
  const basePath = base.pathname === "/" ? "" : base.pathname;
  return url.origin === base.origin && url.pathname.startsWith(`${basePath}/`)
    && UPLOAD_OBJECT_PATH.test(url.pathname.slice(basePath.length));
}

/** S3 서명(SigV4) 쿼리 모양. 지역은 저장소마다 달라서(Supabase는 프로젝트 지역) 형식만 봄 */
function hasValidS3Signature(query: URLSearchParams) {
  const required = ["Algorithm", "Credential", "Date", "Expires", "SignedHeaders", "Signature"];
  if (required.some((field) => query.getAll(`X-Amz-${field}`).length !== 1)) return false;
  const date = query.get("X-Amz-Date") ?? "";
  const credential = query.get("X-Amz-Credential")?.split("/") ?? [];
  const signedHeaders = query.get("X-Amz-SignedHeaders")?.split(";") ?? [];
  return query.get("X-Amz-Algorithm") === "AWS4-HMAC-SHA256"
    && /^[a-f0-9]{64}$/.test(query.get("X-Amz-Signature") ?? "")
    && /^\d{8}T\d{6}Z$/.test(date)
    && /^[1-9]\d{0,5}$/.test(query.get("X-Amz-Expires") ?? "")
    && credential.length === 5 && !!credential[0] && credential[1] === date.slice(0, 8)
    && /^[a-z0-9-]+$/.test(credential[2]) && credential[3] === "s3" && credential[4] === "aws4_request"
    && ["host", "content-length", "content-type", "if-none-match"].every((name) => signedHeaders.includes(name));
}

function requestHeaders(ticket: AdminMediaTicketDto, contentType: string) {
  if (!ticket || !isAdminPlaceMediaId(ticket.mediaId) || typeof ticket.uploadUrl !== "string"
      || !isUploadUrl(ticket.uploadUrl, ticket.mediaId)) throw invalidTicket();
  const fields = Object.entries(ticket.uploadHeaders ?? {});
  if (fields.length !== 2 || fields.some(([key, value]) =>
    typeof value !== "string" || !["content-type", "if-none-match"].includes(key.toLowerCase()),
  )) throw invalidTicket();
  let headers: Headers;
  try {
    headers = new Headers(ticket.uploadHeaders);
  } catch {
    throw invalidTicket();
  }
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

/**
 * Keeps only the ID needed to retry confirmation and the confirmed result.
 * 원본은 형식 · 10MB만 검사하고, 올리는 파일은 회원 사진과 같이 다시 그려 압축한 것(prepareImage: 긴 변 1440px,
 * WebP(안 되면 JPEG) 1MB 목표, EXIF 제거)입니다. 저장소 버킷 최대 크기가 1MB라 원본을 그대로 올리지 않습니다.
 * 다시 시도할 때 같은 파일로 확인하도록 압축본을 캐시에 함께 둡니다.
 */
export async function uploadAdminPlaceImage(
  file: File,
  subject: string,
  cache: AdminPlaceUploadCache,
  onStage: (stage: AdminPlaceUploadStage) => void,
) {
  const validated = validateAdminPlacePhoto(file);
  if (!validated.valid) throw new ApiError(400, "MEDIA_INVALID_FILE", validated.issues[0].message);
  const previous = findAdminPlaceUpload(cache, file, subject);
  if (previous?.confirmed) return previous.confirmed;

  // 같은 단계를 연달아 알리지 않음 (압축도 "업로드 준비" 단계)
  let current: AdminPlaceUploadStage | null = null;
  const enter = (stage: AdminPlaceUploadStage) => {
    if (current !== stage) onStage(stage);
    current = stage;
  };
  if (!previous?.upload) enter("presign");
  const upload = previous?.upload ?? await prepareImage(file);
  const contentType = upload.type;

  async function confirm(mediaId: string) {
    enter("confirm");
    try {
      const result = await http.post<AdminMediaConfirmationDto>(`/admin/media/${encodeURIComponent(mediaId)}/confirm`);
      if (!result || result.mediaId !== mediaId || result.contentType !== contentType || result.sizeBytes !== upload.size
        || typeof result.url !== "string" || !result.url) throw invalidTicket();
      cache.current = { file, subject, upload, mediaId, confirmed: result };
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

  enter("presign");
  const ticket = await http.post<AdminMediaTicketDto>("/admin/media/presigned", { contentType, sizeBytes: upload.size });
  const headers = requestHeaders(ticket, contentType);
  cache.current = { file, subject, upload, mediaId: ticket.mediaId };

  enter("put");
  const response = await fetch(ticket.uploadUrl, {
    method: "PUT", body: upload, headers, credentials: "omit", redirect: "error", referrerPolicy: "no-referrer",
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
  enter("put");
  throw new ApiError(response?.status ?? 0, "MEDIA_PUT_FAILED", "사진을 전송하지 못했어요.");
}
