import { beforeEach, describe, expect, it, vi } from "vitest";
import { ApiError, TERMS_RECONSENT_REQUIRED } from "@/shared/api/errors";

/** stompjs Client를 가짜로 바꿔 연결 생명주기만 확인합니다 (실제 WebSocket 없이). */
interface FakeConfig {
  beforeConnect: (c: FakeClient) => Promise<void>;
  onWebSocketClose: () => void;
}
class FakeClient {
  static instances: FakeClient[] = [];
  active = false;
  connected = false;
  constructor(readonly config: FakeConfig) {
    FakeClient.instances.push(this);
  }
  activate() {
    this.active = true;
  }
  async deactivate() {
    this.active = false;
  }
}

vi.mock("@stomp/stompjs", () => ({ Client: FakeClient, ReconnectionTimeMode: { EXPONENTIAL: 1 } }));

const { createRealtimeConnection } = await import("./connection");

describe("연결 생명주기", () => {
  beforeEach(() => {
    FakeClient.instances = [];
  });

  it("확인 요청이 403이면 연결을 멈추고, 다음 acquire에서 새로 연결한다 (재동의 후 새로 고침 없이 복구)", async () => {
    const connection = createRealtimeConnection(() => "ws://test");
    connection.setProbe(() => Promise.reject(new ApiError(403, TERMS_RECONSENT_REQUIRED, "재동의")));
    const release = connection.acquire();
    const first = FakeClient.instances[0];

    first.config.onWebSocketClose();
    await first.config.beforeConnect(first);

    expect(first.active).toBe(false);
    release();
    connection.acquire();
    expect(FakeClient.instances).toHaveLength(2);
    expect(FakeClient.instances[1].active).toBe(true);
  });

  it("쓰는 곳이 남아 있으면 wake로 다시 연결하고, 연결이 살아 있으면 아무것도 하지 않는다", async () => {
    const connection = createRealtimeConnection(() => "ws://test");
    connection.setProbe(() => Promise.reject(new ApiError(401, "SESSION_EXPIRED", "로그인")));
    connection.acquire();
    const first = FakeClient.instances[0];

    connection.wake();
    expect(FakeClient.instances).toHaveLength(1);

    first.config.onWebSocketClose();
    await first.config.beforeConnect(first);
    connection.wake();
    expect(FakeClient.instances).toHaveLength(2);
  });

  it("네트워크 오류는 멈추지 않는다 (stompjs가 계속 재연결)", async () => {
    const connection = createRealtimeConnection(() => "ws://test");
    connection.setProbe(() => Promise.reject(new TypeError("Failed to fetch")));
    connection.acquire();
    const first = FakeClient.instances[0];

    first.config.onWebSocketClose();
    await first.config.beforeConnect(first);

    expect(first.active).toBe(true);
    connection.acquire();
    expect(FakeClient.instances).toHaveLength(1);
  });
});
