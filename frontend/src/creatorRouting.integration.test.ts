import { createServer, type IncomingMessage, type Server } from "node:http";
import type { AddressInfo } from "node:net";
import { spawn, type ChildProcess } from "node:child_process";
import { createRequire } from "node:module";
import { afterEach, describe, expect, it } from "vitest";

const require = createRequire(import.meta.url);
const nextBin = require.resolve("next/dist/bin/next");

interface Hit { url: string; method: string; cookie?: string; authorization?: string; csrf?: string; body?: string }

function listen(onRequest: (req: IncomingMessage, body: string) => { status?: number; body?: string; cookie?: string }) {
  const hits: Hit[] = [];
  const server = createServer((req, res) => {
    const chunks: Buffer[] = [];
    req.on("data", (chunk) => chunks.push(chunk));
    req.on("end", () => {
      const body = Buffer.concat(chunks).toString("utf8");
      hits.push({
        url: req.url ?? "",
        method: req.method ?? "",
        cookie: req.headers.cookie,
        authorization: typeof req.headers.authorization === "string" ? req.headers.authorization : undefined,
        csrf: typeof req.headers["x-xsrf-token"] === "string" ? req.headers["x-xsrf-token"] : undefined,
        body,
      });
      const result = onRequest(req, body);
      if (result.cookie) res.setHeader("set-cookie", result.cookie);
      res.statusCode = result.status ?? 200;
      res.setHeader("content-type", "application/json");
      res.end(result.body ?? "{}");
    });
  });
  return new Promise<{ server: Server; base: string; hits: Hit[] }>((resolve) => {
    server.listen(0, "127.0.0.1", () => {
      const { port } = server.address() as AddressInfo;
      resolve({ server, base: `http://127.0.0.1:${port}`, hits });
    });
  });
}

function close(server: Server) {
  return new Promise<void>((resolve, reject) => server.close((error) => (error ? reject(error) : resolve())));
}

async function startNext(port: number, env: Record<string, string>) {
  const child = spawn(process.execPath, [nextBin, "dev", "--port", String(port)], {
    cwd: process.cwd(),
    env: { ...process.env, ...env, NODE_ENV: "development", NEXT_TELEMETRY_DISABLED: "1" },
    stdio: ["ignore", "pipe", "pipe"],
  });
  let log = "";
  const ready = new Promise<void>((resolve, reject) => {
    const timer = setTimeout(() => reject(new Error(log.slice(-2000))), 90_000);
    const onData = (chunk: Buffer) => {
      log += chunk.toString("utf8");
      if (log.includes(`localhost:${port}`) || log.includes("Ready")) {
        clearTimeout(timer);
        resolve();
      }
    };
    child.stdout?.on("data", onData);
    child.stderr?.on("data", onData);
    child.on("exit", (code) => {
      clearTimeout(timer);
      reject(new Error(`next dev exited ${code}\n${log.slice(-2000)}`));
    });
  });
  await ready;
  return child;
}

function stop(child: ChildProcess) {
  if (process.platform === "win32" && child.pid) {
    spawn("taskkill", ["/pid", String(child.pid), "/T", "/F"], { stdio: "ignore" });
  } else {
    child.kill();
  }
}

const headers = {
  cookie: "pickong_admin_sid=real-session",
  authorization: "Bearer member-token",
  "x-xsrf-token": "real-csrf",
};

describe("크리에이터 실행 모드 HTTP 라우팅", () => {
  const servers: Server[] = [];
  const children: ChildProcess[] = [];

  afterEach(async () => {
    children.splice(0).forEach(stop);
    await Promise.all(servers.splice(0).map(close));
  });

  it("Mixed에서는 summary와 미구현 API가 Mock에 닿지 않고 실제 경로는 인증 헤더를 유지한다", async () => {
    const mock = await listen(() => ({ cookie: "pickong_admin_sid=from-mock" }));
    const backend = await listen((req) => {
      if (req.headers["x-test-fail"]) return { status: 500, body: JSON.stringify({ status: 500, code: "INTERNAL_SERVER_ERROR", message: "backend failed" }) };
      if (req.url?.startsWith("/api/v1/admin/creators/apply/count")) return { body: JSON.stringify({ pendingCreatorApplications: 2 }) };
      return { body: "{}" };
    });
    servers.push(mock.server, backend.server);
    const port = 43000 + Math.floor(Math.random() * 1000);
    children.push(await startNext(port, { BACKEND_URL: backend.base, API_BASE_URL: mock.base }));
    const origin = `http://127.0.0.1:${port}`;

    const summary = await fetch(origin + "/api/v1/admin/summary", { headers });
    expect(summary.status).toBe(404);
    expect(summary.headers.get("set-cookie")).toBeNull();
    expect(mock.hits).toHaveLength(0);

    const account = await fetch(origin + "/api/v1/me/creator/account", { method: "PUT", headers });
    expect(account.status).toBe(404);
    expect(account.headers.get("set-cookie")).toBeNull();
    expect(mock.hits).toHaveLength(0);
    expect(backend.hits.some((hit) => hit.url.includes("/account"))).toBe(false);

    const payout = await fetch(origin + "/api/v1/me/creator/payout-account", { headers });
    expect(payout.status).toBe(200);
    expect(backend.hits.some((hit) => hit.url === "/api/v1/me/creator/payout-account")).toBe(true);
    expect(mock.hits).toHaveLength(0);

    const count = await fetch(origin + "/api/v1/admin/creators/apply/count", { headers });
    expect(count.status).toBe(200);
    expect(await count.json()).toEqual({ pendingCreatorApplications: 2 });
    expect(backend.hits.some((hit) => hit.url.startsWith("/api/v1/admin/creators/apply/count") && hit.cookie === headers.cookie && hit.authorization === headers.authorization)).toBe(true);
    expect(mock.hits).toHaveLength(0);

    const reviewed = await fetch(origin + "/api/v1/admin/creators/apply?status=REVIEWED", { headers });
    expect(reviewed.status).toBe(200);
    expect(backend.hits.some((hit) => hit.url === "/api/v1/admin/creators/apply?status=REVIEWED")).toBe(true);

    const patch = await fetch(origin + "/api/v1/admin/creators/apply/6f1c0a2e-7b34-4d1a-9c55-2a0e8f4b6d11", {
      method: "PATCH",
      headers: { ...headers, "content-type": "application/json" },
      body: JSON.stringify({ approve: true }),
    });
    expect(patch.status).toBe(200);
    expect(backend.hits.some((hit) => hit.method === "PATCH" && hit.body === "{\"approve\":true}" && hit.csrf === headers["x-xsrf-token"])).toBe(true);

    const failed = await fetch(origin + "/api/v1/creators/apply", {
      method: "POST",
      headers: { ...headers, "content-type": "application/json", "x-test-fail": "1" },
      body: "{}",
    });
    expect(failed.status).toBe(500);
    expect(await failed.json()).toMatchObject({ code: "INTERNAL_SERVER_ERROR" });
    expect(mock.hits).toHaveLength(0);
  }, 120_000);

  it("Mock-only에서는 공식 4000 포트 summary가 Mock 서버에 인증 쿠키와 함께 도착한다", async () => {
    const hits: Hit[] = [];
    const mock = createServer((req, res) => {
      const chunks: Buffer[] = [];
      req.on("data", (chunk) => chunks.push(chunk));
      req.on("end", () => {
        hits.push({ url: req.url ?? "", method: req.method ?? "", cookie: req.headers.cookie, body: Buffer.concat(chunks).toString("utf8") });
        res.setHeader("set-cookie", "pickong_admin_sid=mock-session");
        res.setHeader("content-type", "application/json");
        res.end("{}");
      });
    });
    await new Promise<void>((resolve, reject) => mock.listen(4000, "127.0.0.1", () => resolve()).on("error", reject));
    servers.push(mock);
    const port = 45000 + Math.floor(Math.random() * 1000);
    children.push(await startNext(port, { BACKEND_URL: "", API_BASE_URL: "http://127.0.0.1:4000" }));
    const response = await fetch(`http://127.0.0.1:${port}/api/v1/admin/summary`, { headers });
    expect(response.status).toBe(200);
    expect(hits).toEqual([expect.objectContaining({ url: "/api/v1/admin/summary", cookie: headers.cookie })]);
    expect(response.headers.get("set-cookie")).toContain("mock-session");
  }, 120_000);
});
