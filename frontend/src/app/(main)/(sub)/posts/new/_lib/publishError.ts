import { ApiError } from "@/shared/api/errors";

/**
 * 게시물 작성(POST /feeds) 실패 뒤 다시 누를 때, 이미 올린 사진을 그대로 쓸지 정함
 * - 사진 자체의 문제(MEDIA_*: 없음 · 확인 전 · 실패)나 연결 문제(FEED_PHOTO_*: 중복 · 다른 게시물 사용)면 새로 올려야 됨
 *   같은 id를 다시 보내면 몇 번을 눌러도 같은 오류가 남
 * - 그 밖의 오류(네트워크, 본문 등)는 사진은 멀쩡하니 그대로 다시 씀
 *   사진 수(FEED_PHOTO_LIMIT_EXCEEDED) · 사진 본문(FEED_PHOTO_CAPTION_NOT_ALLOWED, #308)도 사진 파일 문제가 아니라 그대로 씀
 */
const KEEP_PHOTOS = new Set(["FEED_PHOTO_LIMIT_EXCEEDED", "FEED_PHOTO_CAPTION_NOT_ALLOWED"]);

export function shouldReuploadAfter(error: unknown): boolean {
  return (
    error instanceof ApiError &&
    !KEEP_PHOTOS.has(error.code) &&
    (error.code.startsWith("MEDIA_") || error.code.startsWith("FEED_PHOTO_"))
  );
}

/**
 * 화면에 보여 줄 작성 실패 이유
 * FEED_PHOTO_IN_USE는 응답만 잃어버려 게시물이 이미 만들어졌을 때도 남. 그대로 다시 올리면 같은 글이 두 번 생기므로 먼저 확인하게 함
 */
export function publishError(error: unknown): unknown {
  if (error instanceof ApiError && error.code === "FEED_PHOTO_IN_USE") {
    return new ApiError(error.status, error.code, "이미 게시됐을 수 있어요. 피드에서 확인한 뒤, 없으면 다시 눌러 주세요.");
  }
  return error;
}
