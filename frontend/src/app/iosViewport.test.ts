import { describe, expect, it } from "vitest";
import { IOS_VIEWPORT_SCRIPT } from "./iosViewport";

const BASE = "width=device-width, initial-scale=1, viewport-fit=cover";

const UA = {
  iphone:
    "Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Mobile/15E148 Safari/604.1",
  iphoneChrome:
    "Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) CriOS/131.0 Mobile/15E148 Safari/604.1",
  ipad: "Mozilla/5.0 (iPad; CPU OS 18_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Mobile/15E148 Safari/604.1",
  mac: "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Safari/605.1.15",
  android:
    "Mozilla/5.0 (Linux; Android 14; SM-S921N) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36",
};

/** navigator · document를 가짜로 바꿔 스크립트를 실행하고, 실행 뒤 viewport content를 돌려줍니다 (meta가 없으면 null) */
function run({ ua, touch = 0, content = BASE as string | null }: { ua: string; touch?: number; content?: string | null }) {
  let current = content;
  const meta = { getAttribute: () => current, setAttribute: (_: string, value: string) => (current = value) };
  const document = { querySelector: () => (content === null ? null : meta) };
  const navigator = { userAgent: ua, maxTouchPoints: touch };
  new Function("navigator", "document", IOS_VIEWPORT_SCRIPT)(navigator, document);
  return current;
}

describe("IOS_VIEWPORT_SCRIPT", () => {
  it.each([
    ["iPhone 사파리", UA.iphone, 5],
    ["iPhone 크롬", UA.iphoneChrome, 5],
    ["iPad", UA.ipad, 5],
    ["iPadOS (Mac으로 보임)", UA.mac, 5],
  ])("%s이면 maximum-scale=1을 붙인다", (_, ua, touch) => {
    expect(run({ ua, touch })).toBe(`${BASE}, maximum-scale=1`);
  });

  it.each([
    ["안드로이드", UA.android, 5],
    ["Mac 데스크톱", UA.mac, 0],
  ])("%s이면 그대로 둔다", (_, ua, touch) => {
    expect(run({ ua, touch })).toBe(BASE);
  });

  it("이미 maximum-scale이 있으면 다시 붙이지 않는다", () => {
    expect(run({ ua: UA.iphone, content: `${BASE}, maximum-scale=2` })).toBe(`${BASE}, maximum-scale=2`);
  });

  it("viewport meta가 없어도 오류를 내지 않는다", () => {
    expect(run({ ua: UA.iphone, content: null })).toBeNull();
  });
});
