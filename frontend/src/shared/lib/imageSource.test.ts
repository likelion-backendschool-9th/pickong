import { describe, expect, it } from "vitest";
import { skipsImageOptimization } from "./imageSource";

describe("skipsImageOptimization", () => {
  it("기기에서 고른 사진(blob · data)은 최적화하지 않음", () => {
    expect(skipsImageOptimization("blob:http://localhost:3000/abc")).toBe(true);
    expect(skipsImageOptimization("data:image/png;base64,AAAA")).toBe(true);
  });

  it("권한을 확인하고 302하는 우리 API 주소(채팅 사진 · 게시물 대표 사진)는 최적화하지 않음", () => {
    expect(skipsImageOptimization("/api/v1/conversations/1/messages/2/image")).toBe(true);
    expect(skipsImageOptimization("/api/v1/feeds/0b6f7c1e-8a52-4c4b-9a43-0d6f2a1b3c4d/cover")).toBe(true);
  });

  it("저장소 서명 주소는 저장소 종류와 상관없이 최적화하지 않음 (주소가 30분마다 바뀜)", () => {
    expect(
      skipsImageOptimization(
        "https://project-ref.storage.supabase.co/storage/v1/s3/feed-images/feeds/a.webp?X-Amz-Algorithm=AWS4-HMAC-SHA256&X-Amz-Signature=x",
      ),
    ).toBe(true);
    expect(
      skipsImageOptimization("https://pickong-feed.s3.ap-northeast-2.amazonaws.com/feeds/a.webp?X-Amz-Signature=x"),
    ).toBe(true);
  });

  it("그 밖의 주소(공개 주소 · 소셜 프로필 사진 · 앱 안 경로)는 최적화함", () => {
    expect(
      skipsImageOptimization("https://project-ref.supabase.co/storage/v1/object/public/public-images/admin-places/a.webp"),
    ).toBe(false);
    expect(skipsImageOptimization("https://k.kakaocdn.net/img.jpg")).toBe(false);
    expect(skipsImageOptimization("/images/placeholder.png")).toBe(false);
  });

  it("서명 쿼리 이름이 경로에만 있는 주소는 서명 주소로 보지 않음", () => {
    expect(skipsImageOptimization("https://evil.example/X-Amz-Signature/a.webp")).toBe(false);
  });
});
