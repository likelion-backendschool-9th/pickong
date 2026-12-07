import { afterEach, describe, expect, it, vi } from "vitest";
import { readAutoLocate, subscribeAutoLocate, writeAutoLocate } from "./locationPreference";

const store = new Map<string, string>();
vi.stubGlobal("localStorage", {
  getItem: (k: string) => store.get(k) ?? null,
  setItem: (k: string, v: string) => void store.set(k, v),
  removeItem: (k: string) => void store.delete(k),
});

afterEach(() => store.clear());

describe("지도를 열 때 내 위치로 이동", () => {
  it("저장한 적이 없으면 켬", () => {
    expect(readAutoLocate()).toBe(true);
  });

  it("끄고 다시 켜면 저장값을 지움", () => {
    writeAutoLocate(false);
    expect(readAutoLocate()).toBe(false);
    writeAutoLocate(true);
    expect(readAutoLocate()).toBe(true);
    expect(store.size).toBe(0);
  });

  it("바꾸면 구독자에게 알림", () => {
    const listener = vi.fn();
    const unsubscribe = subscribeAutoLocate(listener);
    writeAutoLocate(false);
    expect(listener).toHaveBeenCalledTimes(1);
    unsubscribe();
    writeAutoLocate(true);
    expect(listener).toHaveBeenCalledTimes(1);
  });

  it("저장소를 쓸 수 없으면 켬으로 동작하고 오류를 던지지 않음", () => {
    vi.stubGlobal("localStorage", {
      getItem: () => {
        throw new Error("blocked");
      },
      setItem: () => {
        throw new Error("blocked");
      },
      removeItem: () => {
        throw new Error("blocked");
      },
    });
    expect(readAutoLocate()).toBe(true);
    expect(() => writeAutoLocate(false)).not.toThrow();
  });
});
