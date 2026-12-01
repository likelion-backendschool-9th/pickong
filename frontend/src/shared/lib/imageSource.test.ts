import { describe, expect, it } from "vitest";
import { skipsImageOptimization } from "./imageSource";

describe("skipsImageOptimization", () => {
  it("기기에서 고른 사진(blob · data)은 최적화하지 않음", () => {
    expect(skipsImageOptimization("blob:http://localhost:3000/abc")).toBe(true);
    expect(skipsImageOptimization("data:image/png;base64,AAAA")).toBe(true);
  });

  it("권한을 확인하고 302하는 우리 API 주소(채팅 사진 등)는 최적화하지 않음", () => {
    expect(skipsImageOptimization("/api/v1/conversations/1/messages/2/image")).toBe(true);
  });

  it("저장소 서명 주소는 최적화하지 않음 (주소가 30분마다 바뀜)", () => {
    expect(
      skipsImageOptimization(
        "https://0123456789abcdef0123456789abcdef.r2.cloudflarestorage.com/pickong/feeds/a.webp?X-Amz-Signature=x",
      ),
    ).toBe(true);
  });

  it("그 밖의 주소(공개 주소 · 소셜 프로필 사진 · 앱 안 경로)는 최적화함", () => {
    expect(skipsImageOptimization("https://pub-abc.r2.dev/feeds/a.webp")).toBe(false);
    expect(skipsImageOptimization("https://k.kakaocdn.net/img.jpg")).toBe(false);
    expect(skipsImageOptimization("/images/placeholder.png")).toBe(false);
  });

  it("호스트 이름 끝만 비슷한 주소는 서명 주소로 보지 않음", () => {
    expect(skipsImageOptimization("https://evil.example/r2.cloudflarestorage.com/a.webp")).toBe(false);
  });
});
