import { describe, expect, it } from "vitest";
import { visitSource } from "./visit";

describe("유입 출처", () => {
  it("utm_source를 먼저 쓰고, 없으면 바깥 사이트의 호스트만 남긴다", () => {
    expect(visitSource("?utm_source=insta", "https://blog.example/a?q=1", "pickong.test")).toBe("insta");
    expect(visitSource("", "https://blog.example/a?q=1", "pickong.test")).toBe("blog.example");
  });

  it("직접 방문, 서비스 안 이동, 로그인 복귀는 출처가 없다", () => {
    expect(visitSource("", "", "pickong.test")).toBeNull();
    expect(visitSource("", "https://pickong.test/feed", "pickong.test")).toBeNull();
    expect(visitSource("", "https://kauth.kakao.com/oauth", "pickong.test")).toBeNull();
  });
});
