import { ApiError } from "@/shared/api/errors";
import { http } from "@/shared/api/http";

/*
 * 사진 업로드 API (백엔드 media 모듈, frontend_blueprint 8.9)
 * 발급(presigned) → 브라우저가 저장소(Supabase Storage, S3 호환)에 직접 PUT → 확인(confirm). 서버는 파일 내용을 받지 않음
 * 용도(purpose): 게시물 FEED(비공개 저장소, 게시물 응답의 서명 주소로 봄. #231) · 채팅 MESSAGE · 그룹 채팅방 대표 사진 GROUP_IMAGE(비공개 저장소, common 5.10)
 *   · 저장 장소 사진 SAVED_PLACE(#292, 게시물과 같은 비공개 저장소. 보는 주소는 저장 장소 응답의 photo.url)
 *   · 프로필 사진 PROFILE_IMAGE(#459, 공개 저장소. 확인 응답의 url이 공개 주소이고 PUT /me/profile-image로 붙임)
 */

/** 사진을 어디에 쓰는지. 다른 용도의 사진은 연결할 수 없음(400 MEDIA_PURPOSE_MISMATCH) */
export type MediaPurpose = "FEED" | "MESSAGE" | "GROUP_IMAGE" | "SAVED_PLACE" | "PROFILE_IMAGE";

interface UploadTicketDto {
  mediaId: number;
  /** 저장소에 직접 PUT할 주소. 5분 안에 한 번만 쓸 수 있음 */
  uploadUrl: string;
  /** PUT에 그대로 붙여야 하는 헤더 (서명에 들어가 있어 하나라도 다르면 저장소가 거절함) */
  uploadHeaders: Record<string, string>;
}

interface UploadedMediaDto {
  mediaId: number;
  /** 공개 주소. 비공개 저장소 사진(게시물 FEED · 채팅 MESSAGE · 그룹 대표 사진 GROUP_IMAGE)은 null */
  url: string | null;
  contentType: string;
  sizeBytes: number;
}

export interface UploadedPhoto {
  mediaId: number;
  /** 공개 주소. 게시물 · 채팅 · 그룹 대표 사진은 null (게시물 응답의 서명 주소 · 대화방 사진 주소로 봄) */
  url: string | null;
}

/** 예시 사진처럼 파일이 없는 사진을 주소에서 읽어 옴 (같은 출처의 정적 파일 또는 blob:) */
export async function readImage(url: string): Promise<Blob> {
  const response = await fetch(url);
  if (!response.ok) throw new ApiError(response.status, "IMAGE_READ_FAILED", "사진을 읽지 못했어요. 다른 사진을 골라 주세요.");
  return response.blob();
}

/** 준비한 사진 한 장을 올리고 확인까지 마친 결과 */
export async function uploadPhoto(file: Blob, purpose: MediaPurpose = "FEED"): Promise<UploadedPhoto> {
  const ticket = await http.post<UploadTicketDto>("/media/presigned", { contentType: file.type, sizeBytes: file.size, purpose });

  let stored: Response;
  try {
    // 저장소는 우리 API가 아니라 http(쿠키 · CSRF)를 쓰지 않고 받은 헤더만 붙여 보냄
    // Content-Length는 브라우저가 본문 크기로 직접 채우므로 빼고 보냄 (직접 넣으면 브라우저가 막음)
    const headers = Object.fromEntries(
      Object.entries(ticket.uploadHeaders).filter(([name]) => name.toLowerCase() !== "content-length"),
    );
    stored = await fetch(ticket.uploadUrl, { method: "PUT", headers, body: file });
  } catch {
    throw new ApiError(0, "NETWORK", "사진을 올리지 못했어요. 네트워크를 확인하고 다시 시도해 주세요.");
  }
  if (!stored.ok) {
    throw new ApiError(stored.status, "MEDIA_UPLOAD_REJECTED", "사진을 올리지 못했어요. 다시 시도해 주세요.");
  }

  const uploaded = await http.post<UploadedMediaDto>(`/media/${ticket.mediaId}/confirm`);
  return { mediaId: uploaded.mediaId, url: uploaded.url };
}
