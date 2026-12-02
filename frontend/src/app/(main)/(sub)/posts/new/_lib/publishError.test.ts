import { describe, expect, it } from "vitest";
import { ApiError, errorMessage } from "@/shared/api/errors";
import { publishError, shouldReuploadAfter } from "./publishError";

describe("shouldReuploadAfter", () => {
  it("사진 · 사진 연결 오류면 이미 올린 사진을 버리고 새로 올린다", () => {
    expect(shouldReuploadAfter(new ApiError(404, "MEDIA_NOT_FOUND", ""))).toBe(true);
    expect(shouldReuploadAfter(new ApiError(409, "FEED_PHOTO_IN_USE", ""))).toBe(true);
    expect(shouldReuploadAfter(new ApiError(400, "FEED_PHOTO_DUPLICATED", ""))).toBe(true);
  });

  it("사진 수 · 사진 본문 오류는 사진 파일 문제가 아니라 올린 사진을 그대로 씀 (#308)", () => {
    expect(shouldReuploadAfter(new ApiError(400, "FEED_PHOTO_LIMIT_EXCEEDED", ""))).toBe(false);
    expect(shouldReuploadAfter(new ApiError(400, "FEED_PHOTO_CAPTION_NOT_ALLOWED", ""))).toBe(false);
  });

  it("네트워크 · 본문 오류면 올린 사진을 그대로 다시 쓴다", () => {
    expect(shouldReuploadAfter(new ApiError(0, "NETWORK", ""))).toBe(false);
    expect(shouldReuploadAfter(new ApiError(400, "INVALID_INPUT", ""))).toBe(false);
    expect(shouldReuploadAfter(new Error("모르는 오류"))).toBe(false);
  });
});

describe("publishError", () => {
  it("다른 게시물에서 쓰는 사진 오류는 이미 게시됐는지 먼저 확인하라고 안내한다", () => {
    expect(errorMessage(publishError(new ApiError(409, "FEED_PHOTO_IN_USE", "원래 문구")))).toContain("이미 게시됐을 수 있어요");
  });

  it("그 밖의 오류는 그대로 둔다", () => {
    const error = new ApiError(400, "INVALID_INPUT", "내용은 필수입니다.");
    expect(publishError(error)).toBe(error);
  });
});
