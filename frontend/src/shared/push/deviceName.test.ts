import { describe, expect, it } from "vitest";
import { deviceName } from "./deviceName";

describe("deviceName", () => {
  it("브라우저 · 운영체제", () => {
    expect(
      deviceName("Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/141.0.0.0 Safari/537.36"),
    ).toBe("Chrome · macOS");
    expect(
      deviceName("Mozilla/5.0 (iPhone; CPU iPhone OS 18_1 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.1 Mobile/15E148 Safari/604.1"),
    ).toBe("Safari · iPhone");
    expect(deviceName("Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0")).toBe("Firefox · Windows");
  });

  it("Chrome 기반 브라우저는 Chrome보다 먼저 알아봄", () => {
    expect(
      deviceName("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/141.0 Safari/537.36 Edg/141.0"),
    ).toBe("Edge · Windows");
    expect(
      deviceName("Mozilla/5.0 (Linux; Android 14; SM-S921N) AppleWebKit/537.36 (KHTML, like Gecko) SamsungBrowser/27.0 Chrome/125.0 Mobile Safari/537.36"),
    ).toBe("삼성 인터넷 · Android");
    expect(
      deviceName("Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0 Whale/4.33 Safari/537.36"),
    ).toBe("웨일 · macOS");
  });

  it("알 수 없으면 아는 쪽만, 둘 다 모르면 '웹 브라우저'", () => {
    expect(deviceName("SomeBot/1.0 (Linux)")).toBe("Linux");
    expect(deviceName("")).toBe("웹 브라우저");
  });
});
