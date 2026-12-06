import { describe, expect, it } from "vitest";
import { SPLASH_SEEN_KEY, splashScript } from "./splashScript";

type Run = { path?: string; search?: string; seen?: boolean; storageThrows?: boolean; allowForce?: boolean };

/** 브라우저 전역(document · location · sessionStorage)을 가짜로 바꿔 스크립트를 실행하고 결과를 돌려줍니다 */
function run({ path = "/feed", search = "", seen = false, storageThrows = false, allowForce = false }: Run) {
  const store = new Map<string, string>(seen ? [[SPLASH_SEEN_KEY, "1"]] : []);
  const attrs = new Map<string, string>();
  const sessionStorage = {
    getItem: (key: string) => {
      if (storageThrows) throw new Error("SecurityError");
      return store.get(key) ?? null;
    },
    setItem: (key: string, value: string) => {
      if (storageThrows) throw new Error("SecurityError");
      store.set(key, value);
    },
  };
  const document = { documentElement: { setAttribute: (name: string, value: string) => attrs.set(name, value) } };
  const location = { pathname: path, search };
  new Function("document", "location", "sessionStorage", splashScript({ allowForce }))(document, location, sessionStorage);
  return { plays: attrs.get("data-splash") === "play", seen: store.get(SPLASH_SEEN_KEY) === "1" };
}

describe("splashScript", () => {
  it("이 탭에서 처음이면 재생하고 바로 기록합니다", () => {
    expect(run({})).toEqual({ plays: true, seen: true });
  });

  it("로그인 전 첫 화면에서도 재생합니다", () => {
    expect(run({ path: "/" }).plays).toBe(true);
  });

  it("이미 재생한 탭(새로고침 · 로그인 후 돌아옴)에서는 생략합니다", () => {
    expect(run({ seen: true }).plays).toBe(false);
  });

  it("관리자 화면과 개발용 미리보기에서는 생략하고 기록하지도 않습니다", () => {
    expect(run({ path: "/admin" })).toEqual({ plays: false, seen: false });
    expect(run({ path: "/admin/users" }).plays).toBe(false);
    expect(run({ path: "/administrator" }).plays).toBe(true);
    expect(run({ path: "/dev/splash" }).plays).toBe(false);
  });

  it("sessionStorage를 쓸 수 없으면 오류 없이 생략합니다", () => {
    expect(run({ storageThrows: true }).plays).toBe(false);
  });

  it("개발 환경에서는 ?splash로 다시 볼 수 있습니다", () => {
    expect(run({ seen: true, search: "?splash", allowForce: true }).plays).toBe(true);
    expect(run({ seen: true, search: "?tab=post&splash=1", allowForce: true }).plays).toBe(true);
    expect(run({ seen: true, search: "?splashy", allowForce: true }).plays).toBe(false);
  });

  it("운영 빌드에서는 ?splash를 무시합니다", () => {
    expect(run({ seen: true, search: "?splash", allowForce: false }).plays).toBe(false);
    expect(splashScript({ allowForce: false })).not.toContain("location.search");
  });
});
