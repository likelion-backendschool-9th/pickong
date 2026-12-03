import { createServer, type Server } from "node:http";
import type { AddressInfo } from "node:net";
import { afterAll, beforeAll, describe, expect, it } from "vitest";
import { createRouter } from "../router.ts";
import { importRoutes } from "./imports.ts";

/** 링크 가져오기 mock (#333)이 백엔드 /place-imports(common_blueprint 5.18)와 같은 계약인지 확인합니다. */
describe("링크 가져오기 mock", () => {
  let server: Server;
  let base: string;

  beforeAll(async () => {
    const router = createRouter(importRoutes);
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

  it("시작: 201 RUNNING · 시작 전 단계 0 · 후보 없음, 텍스트는 앞 100자만", async () => {
    const started = await call("POST", "/api/v1/place-imports", { url: "https://blog.example.com/seongsu" });
    expect(started.status).toBe(201);
    expect(started.json).toMatchObject({
      source: { type: "URL", value: "https://blog.example.com/seongsu" },
      status: "RUNNING",
      step: 0,
      totalSteps: 4,
      failureCode: null,
      candidates: [],
    });

    const text = await call("POST", "/api/v1/place-imports", { text: "가".repeat(150) });
    expect(text.json.source).toEqual({ type: "TEXT", value: "가".repeat(100) });
  });

  it("그만두기: 204 후 CANCELED, 없는 작업은 404", async () => {
    const { json } = await call("POST", "/api/v1/place-imports", { url: "https://blog.example.com/a" });
    expect((await call("DELETE", `/api/v1/place-imports/${json.id}`)).status).toBe(204);
    expect((await call("GET", `/api/v1/place-imports/${json.id}`)).json.status).toBe("CANCELED");
    expect((await call("GET", "/api/v1/place-imports/nope")).status).toBe(404);
  });

  it("입력 오류는 백엔드와 같은 코드", async () => {
    const codes = await Promise.all([
      call("POST", "/api/v1/place-imports", {}),
      call("POST", "/api/v1/place-imports", { url: "https://a.com/x", text: "본문" }),
      call("POST", "/api/v1/place-imports", { url: "blog.example.com" }),
      call("POST", "/api/v1/place-imports", { text: "가".repeat(20_001) }),
    ]);
    expect(codes.map((r) => [r.status, r.json.code])).toEqual([
      [400, "IMPORT_SOURCE_REQUIRED"],
      [400, "IMPORT_SOURCE_CONFLICT"],
      [400, "INVALID_IMPORT_URL"],
      [400, "IMPORT_TEXT_TOO_LONG"],
    ]);
  });
});
