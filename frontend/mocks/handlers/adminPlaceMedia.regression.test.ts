import { readFile } from "node:fs/promises";
import { createServer, request, type IncomingMessage, type Server } from "node:http";
import type { AddressInfo } from "node:net";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import type { AdminMediaConfirmationDto, AdminMediaTicketDto } from "@/app/(admin)/admin/places/_api/dto";
import { resetAdminPlaceMedia } from "../lib/adminPlaceMedia.ts";
import { resetAdminPlaces } from "../lib/adminPlaces.ts";
import { createRouter } from "../router.ts";
import { adminAuthRoutes, requireAdmin } from "./adminAuth.ts";
import { adminPlaceMediaRoutes, handleAdminPlaceMedia } from "./adminPlaceMedia.ts";
import { adminPlaceRoutes } from "./adminPlaces.ts";
import { authRoutes } from "./auth.ts";

const media = "/api/v1/admin/media";
const places = "/api/v1/admin/places";
const png = Buffer.from("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAIAAACQd1PeAAAADElEQVR4nGNgYGAAAAAEAAH2FzhVAAAAAElFTkSuQmCC", "base64");
const otherPng = Buffer.from("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAIAAACQd1PeAAAADElEQVR4nGP4//8/AAX+Av4N70a4AAAAAElFTkSuQmCC", "base64");
const webp = Buffer.from("UklGRiQAAABXRUJQVlA4IBgAAAAwAQCdASoBAAEAAUAmJaQAA3AA/v02aAA=", "base64");
const jpeg = () => readFile(new URL("../../public/images/photos/cafe.jpg", import.meta.url));
const placeInput = { name: "테스트 카페", address: "서울", category: "CAFE", lat: 37.5, lng: 127 };
const fixturePlace = `${places}/11111111-1111-4111-8111-111111111111`;
const maxBytes = 10 * 1024 * 1024;

let base: string;
let server: Server;
let now: number;
let observePut: ((req: IncomingMessage) => void) | undefined;
const adminSessions = new Set<Headers>();

beforeEach(async () => {
  resetAdminPlaceMedia();
  resetAdminPlaces();
  now = Date.now();
  vi.spyOn(Date, "now").mockImplementation(() => now);
  const router = createRouter([...authRoutes, ...adminAuthRoutes, ...adminPlaceRoutes.map(requireAdmin),
    ...adminPlaceMediaRoutes.map(requireAdmin),
    { method: "POST", path: "/api/v1/test-json", delay: 0, handler: ({ body }) => body },
  ]);
  server = createServer(async (req, res) => {
    if (req.method === "PUT") observePut?.(req);
    if (await handleAdminPlaceMedia(req, res)) return;
    await router(req, res);
  });
  await new Promise<void>((resolve, reject) => {
    server.once("error", reject);
    server.listen(0, "127.0.0.1", resolve);
  });
  base = `http://127.0.0.1:${(server.address() as AddressInfo).port}`;
});

afterEach(async () => {
  try {
    for (const session of adminSessions) await call("POST", "/api/v1/admin/auth/logout", session);
  } finally {
    adminSessions.clear();
    observePut = undefined;
    vi.restoreAllMocks();
    const closed = new Promise<void>((resolve) => server.close(() => resolve()));
    server.closeAllConnections();
    await closed;
  }
});

function call(method: string, path: string, headers?: HeadersInit, body?: unknown) {
  return fetch(base + path, { method, headers, redirect: "manual", body: body === undefined ? undefined : JSON.stringify(body) });
}

async function login(username = "mock-operator") {
  const csrf = await call("GET", "/api/v1/admin/auth/csrf");
  expect(csrf.status).toBe(204);
  const cookie = csrf.headers.getSetCookie()[0].split(";", 1)[0];
  const headers = new Headers({ cookie, "X-XSRF-TOKEN": cookie.slice("XSRF-TOKEN=".length), "Content-Type": "application/json" });
  const response = await call("POST", "/api/v1/admin/auth/login", headers, { username, password: "mock-admin" });
  expect(response.status).toBe(200);
  const { sessionKey } = await response.json() as { sessionKey: string };
  headers.set("cookie", `${cookie}; ${response.headers.getSetCookie()[0].split(";", 1)[0]}`);
  adminSessions.add(headers);
  return { headers, sessionKey };
}

async function issue(headers: Headers, sizeBytes: number, contentType = "image/png") {
  const response = await call("POST", media + "/presigned", headers, { sizeBytes, contentType });
  expect(response.status).toBe(201);
  return await response.json() as AdminMediaTicketDto;
}

const confirm = (headers: Headers, id: string) => call("POST", `${media}/${encodeURIComponent(id)}/confirm`, headers);

function put(ticket: AdminMediaTicketDto, bytes: Buffer, headers: HeadersInit = ticket.uploadHeaders, path = ticket.uploadUrl) {
  return fetch(base + path, { method: "PUT", headers, body: new Uint8Array(bytes), redirect: "manual", credentials: "omit" });
}

async function confirmed(headers: Headers, bytes = png) {
  const ticket = await issue(headers, bytes.length);
  expect((await put(ticket, bytes)).status).toBe(200);
  const response = await confirm(headers, ticket.mediaId);
  expect(response.status).toBe(200);
  return await response.json() as AdminMediaConfirmationDto;
}

async function expectError(response: Response, status: number, code: string) {
  expect(response.status).toBe(status);
  expect(await response.json()).toMatchObject({ status, code });
}

it("발급은 MIME과 바이트 범위를 검증하고 원본 JSON 정수·요청 구조를 구분한다", async () => {
  const { headers } = await login();
  for (const [type, size] of [[" IMAGE/JPEG ", 1], ["image/png", maxBytes], ["image/webp", 1]] as const) {
    const ticket = await issue(headers, size, type);
    expect(ticket.uploadHeaders).toEqual({ "Content-Type": type.trim().toLowerCase(), "If-None-Match": "*" });
  }
  for (const raw of ['{}', '{"contentType":"image/png"}', '{"sizeBytes":1}', '[{"sizeBytes":1}]', '{"sizeBytes":1',
    '{"contentType":{},"sizeBytes":1}', '{"contentType":"image/png","sizeBytes":[]}', '{"contentType":"image/png","sizeBytes":"1"}',
    '{"contentType":"image/png","sizeBytes":1.5}', '{"contentType":"image/png","sizeBytes":1e0}',
    '{"contentType":"image/png","sizeBytes":9223372036854775808}']) {
    await expectError(await fetch(base + media + "/presigned", { method: "POST", headers, body: raw }), 400, "INVALID_INPUT");
  }
  for (const sizeBytes of [0, -1, maxBytes + 1]) {
    await expectError(await call("POST", media + "/presigned", headers, { contentType: "image/png", sizeBytes }), 400, "MEDIA_TOO_LARGE");
  }
  for (const contentType of ["", "image/gif"]) {
    await expectError(await call("POST", media + "/presigned", headers, { contentType, sizeBytes: 1 }), 400, "MEDIA_TYPE_NOT_ALLOWED");
  }
  const ordinary = await fetch(base + "/api/v1/test-json", {
    method: "POST", headers: { "Content-Type": "application/json" }, body: '{"sizeBytes":1.0,"rating":1.5}',
  });
  expect(ordinary.status).toBe(200);
  expect(await ordinary.json()).toEqual({ sizeBytes: 1, rating: 1.5 });
});

it("잘못된 ID와 누락된 미디어를 구분하고 POST와 PATCH의 null 정책을 지킨다", async () => {
  const { headers } = await login();
  for (const id of ["0", "-1", "+1", "01", "1.0", "1e3", " 1", "9223372036854775808", "mock-uuid"]) {
    await expectError(await confirm(headers, id), 400, "INVALID_INPUT");
  }
  for (const id of ["9007199254740991", "9007199254740992", "9007199254740993", "9223372036854775807"]) {
    await expectError(await confirm(headers, id), 404, "MEDIA_NOT_FOUND");
  }
  for (const mediaId of ["", "0", 1, [], {}, "9223372036854775808"]) {
    await expectError(await call("POST", places, headers, { ...placeInput, mediaId }), 400, "INVALID_INPUT");
    await expectError(await call("PATCH", fixturePlace, headers, { mediaId }), 400, "INVALID_INPUT");
  }
  await expectError(await call("POST", places, headers, { ...placeInput, mediaId: null }), 400, "INVALID_INPUT");
  const clear = await call("PATCH", fixturePlace, headers, { mediaId: null });
  expect(clear.status).toBe(200);
  expect(await clear.json()).toMatchObject({ imageUrl: null });
});

it("PUT은 티켓별 토큰을 요구하며 만료 직전 저장된 파일은 만료 뒤에도 확인할 수 있다", async () => {
  const { headers } = await login();
  const issuedAt = now;
  const first = await issue(headers, png.length);
  const second = await issue(headers, png.length);
  const firstUrl = new URL(first.uploadUrl, base);
  const wrongId = new URL(second.uploadUrl, base);
  for (const path of [firstUrl.pathname, firstUrl.pathname + "?token=" + "x".repeat(43), wrongId.pathname + firstUrl.search,
    first.uploadUrl + "&token=duplicate"]) {
    expect((await put(first, png, first.uploadHeaders, path)).status).toBe(403);
  }
  const cookieOnly = new Headers(first.uploadHeaders);
  cookieOnly.set("cookie", headers.get("cookie") ?? "");
  expect((await put(first, png, cookieOnly, firstUrl.pathname)).status).toBe(403);
  now = issuedAt + 5 * 60_000 - 1;
  expect((await put(first, png)).status).toBe(200);
  now++;
  expect((await put(second, png)).status).toBe(403);
  expect((await confirm(headers, first.mediaId)).status).toBe(200);
  await expectError(await confirm(headers, second.mediaId), 400, "MEDIA_NOT_UPLOADED");
});

it("헤더와 길이가 틀린 PUT은 객체를 만들지 않고 PENDING을 유지한다", async () => {
  const { headers } = await login();
  const ticket = await issue(headers, png.length);
  const invalidHeaders: HeadersInit[] = [
    { "If-None-Match": "*" },
    { "Content-Type": "image/png" },
    { "Content-Type": "image/jpeg", "If-None-Match": "*" },
    { "Content-Type": "image/png", "If-None-Match": "wrong" },
  ];
  for (const uploadHeaders of invalidHeaders) {
    expect((await put(ticket, png, uploadHeaders)).status).toBe(403);
  }
  for (const bytes of [png.subarray(1), Buffer.concat([png, Buffer.from([0])]), Buffer.alloc(maxBytes + 1)]) {
    expect((await put(ticket, bytes)).status).toBe(400);
  }
  const oversizedStream = openPut(ticket, Buffer.concat([png, Buffer.from([0])]));
  oversizedStream.finish();
  expect(await oversizedStream.status).toBe(400);
  for (let attempt = 0; attempt < 2; attempt++) {
    await expectError(await confirm(headers, ticket.mediaId), 400, "MEDIA_NOT_UPLOADED");
  }
  expect((await put(ticket, png)).status).toBe(200);
  expect((await confirm(headers, ticket.mediaId)).status).toBe(200);
});

function openPut(ticket: AdminMediaTicketDto, bytes: Buffer) {
  const { promise, resolve, reject } = Promise.withResolvers<number>();
  const outgoing = request(base + ticket.uploadUrl, { method: "PUT", headers: ticket.uploadHeaders }, (response) => {
    response.resume();
    response.once("end", () => resolve(response.statusCode ?? 0));
  });
  outgoing.once("error", () => reject(new Error("루프백 PUT 연결 실패")));
  outgoing.write(bytes.subarray(0, 1));
  return { status: promise, finish: () => outgoing.end(bytes.subarray(1)), close: () => outgoing.destroy() };
}

it("두 PUT의 본문을 동시에 열어 두면 하나만 저장되며 성공 요청의 바이트를 유지한다", async () => {
  const { headers } = await login();
  expect(otherPng.length).toBe(png.length);
  const ticket = await issue(headers, png.length);
  const bothStarted = Promise.withResolvers<void>();
  let arrivals = 0;
  observePut = (req) => req.once("data", () => { if (++arrivals === 2) bothStarted.resolve(); });
  const puts = [openPut(ticket, png), openPut(ticket, otherPng)];
  const statuses = Promise.all(puts.map(({ status }) => status));
  const timer = setTimeout(() => bothStarted.reject(new Error("두 요청의 본문이 겹치지 않았습니다.")), 2000);
  try {
    await Promise.race([bothStarted.promise, statuses.then(() => { throw new Error("본문 종료 전에 PUT이 응답했습니다."); })]);
    puts.forEach(({ finish }) => finish());
    const results = await statuses;
    expect([...results].sort()).toEqual([200, 412]);
    const response = await confirm(headers, ticket.mediaId);
    expect(response.status).toBe(200);
    const { url } = await response.json() as AdminMediaConfirmationDto;
    expect(Buffer.from(await (await call("GET", url)).arrayBuffer())).toEqual(results[0] === 200 ? png : otherPng);
  } finally {
    clearTimeout(timer);
    puts.forEach(({ close }) => close());
    await Promise.allSettled(puts.map(({ status }) => status));
  }
});

it("세 포맷의 컨테이너를 확인하고 성공 후 반복·동시 confirm의 응답을 보존한다", async () => {
  const { headers } = await login("mock-super-admin");
  for (const [type, bytes] of [["image/jpeg", await jpeg()], ["image/png", png], ["image/webp", webp]] as const) {
    const ticket = await issue(headers, bytes.length, type);
    expect((await put(ticket, bytes)).status).toBe(200);
    const responses = await Promise.all([confirm(headers, ticket.mediaId), confirm(headers, ticket.mediaId)]);
    expect(responses.map(({ status }) => status)).toEqual([200, 200]);
    const [a, b] = await Promise.all(responses.map((response) => response.json()));
    expect(a).toEqual(b);
    expect(a).toMatchObject({ mediaId: ticket.mediaId, contentType: type, sizeBytes: bytes.length });
  }
});

it("손상된 컨테이너와 선언 MIME 불일치를 FAILED로 전환하고 연결을 거부한다", async () => {
  const { headers } = await login();
  const cases = [[ "image/jpeg", (await jpeg()).subarray(0, -1)], ["image/png", png.subarray(0, -1)],
    ["image/webp", webp.subarray(0, -1)], ["image/webp", png]] as const;
  for (const [type, bytes] of cases) {
    const ticket = await issue(headers, bytes.length, type);
    expect((await put(ticket, bytes)).status).toBe(200);
    await expectError(await confirm(headers, ticket.mediaId), 400, "MEDIA_FILE_MISMATCH");
    await expectError(await confirm(headers, ticket.mediaId), 409, "MEDIA_UPLOAD_FAILED");
    await expectError(await call("POST", places, headers, { ...placeInput, mediaId: ticket.mediaId }), 409, "MEDIA_UPLOAD_FAILED");
  }
});

it("계정 소유권은 재로그인 후 유지되고 타 계정에는 없는 미디어와 같은 응답을 반환한다", async () => {
  const owner = await login();
  const other = await login("mock-super-admin");
  const image = await confirmed(owner.headers);
  expect((await call("POST", "/api/v1/admin/auth/logout", owner.headers)).status).toBe(204);
  adminSessions.delete(owner.headers);
  await expectError(await confirm(owner.headers, image.mediaId), 401, "UNAUTHORIZED");
  const renewed = await login();
  expect(renewed.sessionKey !== owner.sessionKey).toBe(true);
  expect(await (await confirm(renewed.headers, image.mediaId)).json()).toEqual(image);
  const own = await call("POST", places, renewed.headers, { ...placeInput, mediaId: image.mediaId });
  expect(own.status).toBe(201);
  const foreign = await confirm(other.headers, image.mediaId);
  const missing = await confirm(other.headers, "9999");
  expect(foreign.status).toBe(404);
  expect(missing.status).toBe(404);
  expect(await foreign.json()).toEqual(await missing.json());
  await expectError(await call("POST", places, other.headers, { ...placeInput, mediaId: image.mediaId }), 404, "MEDIA_NOT_FOUND");
  await expectError(await call("PATCH", fixturePlace, other.headers, { mediaId: image.mediaId }), 404, "MEDIA_NOT_FOUND");
});

it("관리자 JSON 쓰기는 역할과 CSRF를 적용하고 회원 세션·만료 세션을 거부한다", async () => {
  const operator = await login();
  const cs = await login("mock-cs");
  const disabled = await call("POST", "/api/v1/admin/auth/login", operator.headers, { username: "not-configured", password: "mock-admin" });
  expect(disabled.status).toBe(401);
  const oauth = await call("GET", "/api/v1/auth/oauth2/authorization/kakao");
  const stateCookie = oauth.headers.getSetCookie()[0].split(";", 1)[0];
  await oauth.body?.cancel();
  const state = stateCookie.slice("pickong_oauth_state=".length);
  const session = await call("GET", "/api/v1/auth/oauth2/callback/kakao?" + new URLSearchParams({ state, code: "id:kakao-seoyeon" }),
    { cookie: stateCookie });
  expect(session.status).toBe(302);
  const member = session.headers.getSetCookie().map((value) => value.split(";", 1)[0])
    .filter((cookie) => cookie.startsWith("pickong_at=") || cookie.startsWith("pickong_rt="));
  expect(member).toHaveLength(2);
  const noCsrf = new Headers(operator.headers);
  noCsrf.delete("X-XSRF-TOKEN");
  const wrongCsrf = new Headers(operator.headers);
  wrongCsrf.set("X-XSRF-TOKEN", "incorrect");
  const writes = [
    [media + "/presigned", { contentType: "image/png", sizeBytes: 1 }], [media + "/1/confirm", undefined],
    [places, { ...placeInput, mediaId: "1" }],
  ] as const;
  try {
    for (const [path, body] of writes) {
      const memberHeaders = { cookie: member.join("; "), "Content-Type": "application/json" };
      await expectError(await call("POST", path, { "Content-Type": "application/json" }, body), 401, "UNAUTHORIZED");
      await expectError(await call("POST", path, memberHeaders, body), 401, "UNAUTHORIZED");
      for (const rejected of [cs.headers, noCsrf, wrongCsrf]) {
        await expectError(await call("POST", path, rejected, body), 403, "FORBIDDEN");
      }
    }
  } finally {
    await call("POST", "/api/v1/auth/logout", { cookie: member.join("; ") });
  }
  now += 15 * 60_000;
  for (const [path, body] of writes) {
    await expectError(await call("POST", path, operator.headers, body), 401, "UNAUTHORIZED");
  }
});

it("장소 사진을 교체·해제하면 미디어를 재사용할 수 있고 삭제된 장소는 점유를 유지한다", async () => {
  const { headers } = await login("mock-super-admin");
  const emptyResponse = await call("POST", places, headers, placeInput);
  expect(emptyResponse.status).toBe(201);
  const empty = await emptyResponse.json();
  expect(empty.imageUrl).toBeNull();
  const first = await confirmed(headers);
  expect(first.mediaId).toBe("1");
  const second = await confirmed(headers, otherPng);
  const path = `${places}/${empty.id}`;
  const attach = async (mediaId: string | null, url: string | null) => {
    const response = await call("PATCH", path, headers, { mediaId });
    expect(response.status).toBe(200);
    expect(await response.json()).toMatchObject({ imageUrl: url });
  };
  await attach(first.mediaId, first.url);
  await attach(first.mediaId, first.url);
  await attach(second.mediaId, second.url);
  const reused = await call("POST", places, headers, { ...placeInput, mediaId: first.mediaId });
  expect(reused.status).toBe(201);
  const deleted = await reused.json();
  await attach(null, null);
  expect(await (await call("GET", path, headers)).json()).toMatchObject({ imageUrl: null });
  await attach(second.mediaId, second.url);
  expect((await call("DELETE", `${places}/${deleted.id}`, headers)).status).toBe(204);
  expect((await call("GET", `${places}/${deleted.id}`, headers)).status).toBe(404);
  const pending = await issue(headers, png.length);
  for (const [id, status, code] of [[pending.mediaId, 400, "MEDIA_NOT_UPLOADED"], ["99999", 404, "MEDIA_NOT_FOUND"],
    [first.mediaId, 409, "PLACE_IMAGE_ALREADY_LINKED"]] as const) {
    await expectError(await call("PATCH", path, headers, { name: "실패 시 변경 금지", mediaId: id }), status, code);
    expect(await (await call("GET", path, headers)).json()).toMatchObject({ name: placeInput.name, imageUrl: second.url });
  }
});

it("같은 미디어를 두 장소에 동시에 연결하면 한 요청만 저장된다", async () => {
  const { headers } = await login();
  const image = await confirmed(headers);
  const responses = await Promise.all(["첫 장소", "둘째 장소"].map((name) =>
    call("POST", places, headers, { ...placeInput, name, mediaId: image.mediaId })));
  expect(responses.map(({ status }) => status).sort()).toEqual([201, 409]);
  const rejected = responses.find((response) => response.status === 409);
  expect(await rejected?.json()).toMatchObject({ code: "PLACE_IMAGE_ALREADY_LINKED" });
  const list = await (await call("GET", places, headers)).json() as { imageUrl: string | null }[];
  expect(list.filter(({ imageUrl }) => imageUrl === image.url)).toHaveLength(1);
});

it("구형 이미지 쓰기는 인증된 업로더만 허용하고 신규 이미지의 변형 URL도 거부한다", async () => {
  const owner = await login();
  const other = await login("mock-super-admin");
  const legacyPath = places + "/mock-media";
  const legacyPost = (headers: HeadersInit) => fetch(base + legacyPath, { method: "POST", headers, body: new Uint8Array(png) });
  await expectError(await legacyPost({ "Content-Type": "image/png" }), 401, "UNAUTHORIZED");
  const missingCsrf = new Headers(owner.headers);
  missingCsrf.set("Content-Type", "image/png");
  missingCsrf.delete("X-XSRF-TOKEN");
  await expectError(await legacyPost(missingCsrf), 403, "FORBIDDEN");
  const binaryHeaders = new Headers(owner.headers);
  binaryHeaders.set("Content-Type", "image/png");
  const uploaded = await legacyPost(binaryHeaders);
  expect(uploaded.status).toBe(201);
  const { imageUrl } = await uploaded.json();
  expect((await call("POST", places, owner.headers, { ...placeInput, imageUrl })).status).toBe(201);
  await expectError(await call("PATCH", fixturePlace, other.headers, { imageUrl }), 400, "INVALID_INPUT");
  const fresh = await confirmed(owner.headers);
  for (const url of [fresh.url, base + fresh.url, fresh.url + "?x=1", "/images/.." + fresh.url,
    "/images/%2e%2e" + fresh.url, fresh.url.replace("/api/", "/%61pi/"), "https://other.example.invalid/image.jpg"]) {
    await expectError(await call("POST", places, owner.headers, { ...placeInput, imageUrl: url }), 400, "INVALID_INPUT");
  }
  expect(await (await call("GET", fixturePlace, owner.headers)).json()).toMatchObject({ imageUrl: "/images/photos/cafe.jpg" });
});
