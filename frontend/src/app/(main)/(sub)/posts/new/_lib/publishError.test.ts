import { describe, expect, it } from "vitest";
import { ApiError, errorMessage } from "@/shared/api/errors";
import { contentError } from "./draft";
import { publishError, shouldReuploadAfter } from "./publishError";

describe("contentError", () => {
  it("공백만 있는 본문은 백엔드(@NotBlank)처럼 거절한다", () => {
    expect(contentError("")).toBe("본문을 입력해 주세요.");
    expect(contentError("   \n ")).toBe("본문을 입력해 주세요.");
    expect(contentError("오늘 다녀온 곳")).toBeNull();
  });
});

describe("shouldReuploadAfter", () => {
  it("사진 · 사진 연결 오류면 이미 올린 사진을 버리고 새로 올린다", () => {
    expect(shouldReuploadAfter(new ApiError(404, "MEDIA_NOT_FOUND", ""))).toBe(true);
    expect(shouldReuploadAfter(new ApiError(409, "FEED_PHOTO_IN_USE", ""))).toBe(true);
    expect(shouldReuploadAfter(new ApiError(400, "FEED_PHOTO_DUPLICATED", ""))).toBe(true);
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
