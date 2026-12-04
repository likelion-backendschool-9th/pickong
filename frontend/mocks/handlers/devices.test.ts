import { createServer, type Server } from "node:http";
import type { AddressInfo } from "node:net";
import { afterAll, beforeAll, describe, expect, it } from "vitest";
import { createRouter } from "../router.ts";
import { accountRoutes } from "./account.ts";

/** 푸시 기기 mock (#383)이 백엔드 /me/devices(common 5.21)와 같은 계약인지 확인합니다. */
describe("푸시 기기 mock", () => {
  let server: Server;
  let base: string;

  beforeAll(async () => {
    const router = createRouter(accountRoutes);
    server = createServer((req, res) => router(req, res));
    await new Promise<void>((resolve) => server.listen(0, "127.0.0.1", () => resolve()));
    base = `http://127.0.0.1:${(server.address() as AddressInfo).port}`;
  });

  afterAll(async () => {
    await new Promise<void>((resolve, reject) => server.close((error) => (error ? reject(error) : resolve())));
  });

  const call = async (method: string, path: string, body?: unknown) => {
    const response = await fetch(`${base}${path}`, {
      method,
      headers: body === undefined ? {} : { "Content-Type": "application/json" },
      body: body === undefined ? undefined : JSON.stringify(body),
    });
    const text = await response.text();
    return { status: response.status, json: text ? JSON.parse(text) : undefined };
  };

  it("등록: 처음이면 기기별 푸시를 켜고 토큰은 응답에 없음. 같은 토큰은 같은 기기이고 꺼 둔 설정을 유지", async () => {
    const first = await call("POST", "/api/v1/me/devices", { token: "t-new", platform: "WEB", name: " Chrome · macOS " });
    expect(first.status).toBe(200);
    expect(first.json).toMatchObject({ name: "Chrome · macOS", platform: "WEB", pushEnabled: true });
    expect(first.json.token).toBeUndefined();

    await call("PATCH", `/api/v1/me/devices/${first.json.id}`, { pushEnabled: false });
    const again = await call("POST", "/api/v1/me/devices", { token: "t-new", platform: "WEB", name: "Chrome 2" });
    expect(again.json).toMatchObject({ id: first.json.id, name: "Chrome 2", pushEnabled: false });

    const list = await call("GET", "/api/v1/me/devices");
    expect(list.json[0].id).toBe(first.json.id); // 마지막 사용 최근 순
    expect(list.json.filter((d: { id: string }) => d.id === first.json.id)).toHaveLength(1);

    await call("DELETE", `/api/v1/me/devices/${first.json.id}`);
  });

  it("이름이 비면 플랫폼 이름, 오류는 백엔드와 같은 코드", async () => {
    const unnamed = await call("POST", "/api/v1/me/devices", { token: "t-ios", platform: "IOS" });
    expect(unnamed.json.name).toBe("iOS 앱");
    await call("DELETE", `/api/v1/me/devices/${unnamed.json.id}`);

    expect((await call("POST", "/api/v1/me/devices", { token: " ", platform: "WEB" })).json.code).toBe("INVALID_DEVICE_TOKEN");
    expect((await call("POST", "/api/v1/me/devices", { token: "t", platform: "web" })).json.code).toBe("INVALID_DEVICE_PLATFORM");
    expect((await call("PATCH", "/api/v1/me/devices/1", { pushEnabled: 1 })).json.code).toBe("INVALID_INPUT");
    const missing = await call("DELETE", "/api/v1/me/devices/999");
    expect(missing.status).toBe(404);
    expect(missing.json.code).toBe("DEVICE_NOT_FOUND");
  });
});
