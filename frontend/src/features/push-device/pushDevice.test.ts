import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

const push = vi.hoisted(() => ({
  support: "supported" as string,
  permission: "granted" as NotificationPermission,
}));
const api = vi.hoisted(() => ({ register: vi.fn(async () => "d-1"), remove: vi.fn(async () => undefined) }));

vi.mock("@/shared/push", () => ({
  pushSupport: () => push.support,
  pushPermission: () => push.permission,
  requestPushPermission: async () => push.permission,
  getPushToken: async () => "token-1",
  deviceName: () => "Mac · Chrome",
}));
vi.mock("./deviceApi", () => ({ deviceApi: api }));

const { enablePushOnThisDevice, optOutThisDevice, syncPushDevice, unregisterThisDevice } = await import("./pushDevice");
const { isPushOptedOut, thisDeviceId } = await import("./thisDevice");

/** 등록 · 해제 · 자동 재등록 흐름 (#383 리뷰): 목록에서 뺀 브라우저는 앱을 열어도 다시 등록하지 않습니다. */
describe("이 기기 푸시 등록", () => {
  beforeEach(() => {
    const store = new Map<string, string>();
    vi.stubGlobal("localStorage", {
      getItem: (k: string) => store.get(k) ?? null,
      setItem: (k: string, v: string) => void store.set(k, v),
      removeItem: (k: string) => void store.delete(k),
    });
    vi.stubGlobal("navigator", { userAgent: "test" });
    push.support = "supported";
    push.permission = "granted";
    api.register.mockClear();
    api.remove.mockClear();
  });

  afterEach(() => vi.unstubAllGlobals());

  it("허용한 브라우저는 앱을 열 때 조용히 등록하고 id를 기억한다", async () => {
    expect(await syncPushDevice()).toBe(true);
    expect(api.register).toHaveBeenCalledWith("token-1", "Mac · Chrome");
    expect(thisDeviceId()).toBe("d-1");
  });

  it("권한이 없으면 자동 등록하지 않는다", async () => {
    push.permission = "default";
    expect(await syncPushDevice()).toBe(false);
    expect(api.register).not.toHaveBeenCalled();
  });

  it("목록에서 뺀 브라우저는 권한이 남아 있어도 다시 등록하지 않는다", async () => {
    await syncPushDevice();
    optOutThisDevice();

    expect(thisDeviceId()).toBeNull();
    expect(isPushOptedOut()).toBe(true);
    api.register.mockClear();
    expect(await syncPushDevice()).toBe(false);
    expect(api.register).not.toHaveBeenCalled();
  });

  it("'이 기기' 카드에서 다시 켜면 뺀 표시를 지우고 등록한다", async () => {
    optOutThisDevice();

    expect(await enablePushOnThisDevice()).toBe("d-1");
    expect(isPushOptedOut()).toBe(false);
    expect(await syncPushDevice()).toBe(true);
  });

  it("로그아웃은 등록을 해제하지만 뺀 표시는 남기지 않는다 (다음에 로그인한 계정은 자동 등록)", async () => {
    await syncPushDevice();
    await unregisterThisDevice();

    expect(api.remove).toHaveBeenCalledWith("d-1");
    expect(thisDeviceId()).toBeNull();
    expect(isPushOptedOut()).toBe(false);
  });
});
