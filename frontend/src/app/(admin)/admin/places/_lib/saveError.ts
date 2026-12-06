import { ApiError, errorMessage } from "@/shared/api/errors";
import type { AdminPlaceUploadStage } from "../_api/adminPlaceUpload";

export type AdminPlaceWriteStage = AdminPlaceUploadStage | "save";

export function adminPlaceAccessError(cause: unknown) {
  if (!(cause instanceof ApiError)) return null;
  if (cause.status === 401) return "관리자 로그인이 필요하거나 인증이 만료됐어요.";
  if (cause.code === "INVALID_CSRF_TOKEN") return "요청을 확인할 수 없어요. 새로고침한 뒤 다시 시도해 주세요.";
  if (cause.code === "FORBIDDEN") return "관리자 권한이 없어요.";
  return null;
}

const mediaErrors: Record<string, string> = {
  MEDIA_NOT_FOUND: "사진을 찾을 수 없어요. 사진을 다시 올려 주세요.",
  MEDIA_NOT_UPLOADED: "사진 업로드가 끝나지 않았어요. 다시 시도해 주세요.",
  MEDIA_FILE_MISMATCH: "사진의 형식 또는 크기가 맞지 않아요. 다른 파일을 선택해 주세요.",
  MEDIA_UPLOAD_FAILED: "실패한 업로드예요. 새로 올려 주세요.",
  MEDIA_STORAGE_UNAVAILABLE: "사진 저장소에 연결할 수 없어요. 잠시 후 다시 시도해 주세요.",
  MEDIA_UPLOAD_ORIGIN_UNCONFIGURED: "사진 업로드 주소가 설정되지 않았어요. 관리자에게 문의해 주세요.",
  MEDIA_TYPE_NOT_ALLOWED: "JPEG, PNG, WEBP 사진만 올릴 수 있어요.",
  MEDIA_TOO_LARGE: "사진은 10MB까지 올릴 수 있어요.",
  PLACE_IMAGE_ALREADY_LINKED: "이미 장소에 연결된 사진이에요. 저장 결과를 먼저 확인해 주세요.",
};

export function adminPlaceWriteProgress(stage: AdminPlaceWriteStage) {
  return { presign: "사진 업로드를 준비하고 있어요.", put: "사진을 전송하고 있어요.",
    confirm: "업로드한 사진을 확인하고 있어요.", save: "장소를 저장하고 있어요." }[stage];
}

/**
 * 사진 업로드가 실패하면 장소 저장을 시도하지 않았다는 안내를 씁니다.
 * 장소 저장 자체의 오류는 등록·수정 문구를 유지합니다.
 */
export function adminPlaceWriteErrorMessage(mode: "create" | "update", stage: AdminPlaceWriteStage, cause: unknown) {
  const accessError = adminPlaceAccessError(cause);
  if (accessError) return accessError;
  if (stage !== "save") {
    // 사진 압축 실패(ImagePrepareError)는 그 안내 문구를 그대로 씀 (형식을 읽지 못함 · 너무 큼)
    const detail = cause instanceof ApiError
      ? mediaErrors[cause.code] ?? (cause.code === "IMAGE_PREPARE_FAILED" ? cause.message : undefined)
      : undefined;
    const message = detail ?? { presign: "사진 업로드를 시작하지 못했어요.", put: "사진을 전송하지 못했어요.",
      confirm: "업로드한 사진을 확인하지 못했어요." }[stage];
    return `${message} 장소는 ${mode === "create" ? "등록" : "수정"}하지 않았어요.`;
  }
  if (cause instanceof ApiError) {
    if (mediaErrors[cause.code]) return mediaErrors[cause.code];
    if (cause.code === "INVALID_INPUT") return "장소 입력값을 확인해 주세요.";
    if (cause.code === "DUPLICATE_REQUEST") return "이미 처리된 요청이에요. 저장 결과를 확인해 주세요.";
  }
  if (cause instanceof ApiError && cause.status === 0) {
    return mode === "create"
      ? "등록 결과를 확인하지 못했어요. 목록에서 장소가 생겼는지 확인한 뒤 다시 시도해 주세요."
      : "수정 결과를 확인하지 못했어요. 상세 내용을 다시 확인해 주세요.";
  }
  if (mode === "update" && cause instanceof ApiError && cause.status === 404) return "이미 삭제되었거나 찾을 수 없는 장소예요.";
  if (mode === "update" && cause instanceof ApiError && cause.code === "PLACE_NOT_MANAGEABLE") return "현재 수정할 수 없는 장소예요.";
  if (cause instanceof ApiError && cause.status >= 500) {
    return mode === "update" ? "장소를 수정하지 못했어요. 다시 시도해 주세요." : "장소를 등록하지 못했어요. 다시 시도해 주세요.";
  }
  return errorMessage(cause);
}
