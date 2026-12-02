import { createServer, type Server } from "node:http";
import type { AddressInfo } from "node:net";
import { afterEach, describe, expect, it, vi } from "vitest";
import { adminPlaceApi } from "@/app/(admin)/admin/places/_api/adminPlaceApi";
import { uploadAdminPlaceImage } from "@/app/(admin)/admin/places/_api/adminPlaceUpload";
import type { AdminMediaTicketDto } from "@/app/(admin)/admin/places/_api/dto";
import { toAdminPlaceCreateRequest } from "@/app/(admin)/admin/places/_api/mapper";
import { adminPlaceWriteSubject } from "@/app/(admin)/admin/places/_lib/writeAccess";
import { http } from "@/shared/api/http";
import { db } from "../db.ts";
import { adminAuthRoutes, requireAdmin } from "./adminAuth.ts";
import { adminPlaceRoutes } from "./adminPlaces.ts";
import { adminPlaceMediaRoutes, handleAdminPlaceMedia } from "./adminPlaceMedia.ts";
import { resetAdminPlaceMedia } from "../lib/adminPlaceMedia.ts";
import { resetAdminPlaces } from "../lib/adminPlaces.ts";

// 브라우저 canvas가 없는 테스트 환경: 압축(prepareImage)은 원본을 그대로 돌려줌 (Mock 서버의 PNG 검사를 그대로 확인)
vi.mock("@/shared/lib/image", async (importOriginal) => ({
  ...(await importOriginal<typeof import("@/shared/lib/image")>()),
  prepareImage: async (file: Blob) => file,
}));
import { createRouter } from "../router.ts";

const jpeg = Buffer.from([0xff, 0xd8, 0xff, 0x00, 0x11]);
const png = Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, 0x00]);
const webp = Buffer.concat([Buffer.from("RIFF"), Buffer.from([0, 0, 0, 0]), Buffer.from("WEBP"), Buffer.from([1])]);
const tinyPng = Buffer.from(
  "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAIAAACQd1PeAAAADElEQVR4nGNgYGAAAAAEAAH2FzhVAAAAAElFTkSuQmCC",
  "base64",
);

describe("관리자 장소 Mock 사진", () => {
  let server: Server;
  let base: string;
  const logouts: (() => Promise<void>)[] = [];

  afterEach(async () => {
    vi.unstubAllGlobals();
    try {
      for (const logout of logouts.splice(0)) await logout();
    } finally {
      resetAdminPlaceMedia();
      resetAdminPlaces();
      if (server) await new Promise<void>((resolve, reject) => server.close((error) => (error ? reject(error) : resolve())));
    }
  });

  async function up() {
    resetAdminPlaceMedia();
    resetAdminPlaces();
    const router = createRouter([...adminAuthRoutes, ...adminPlaceRoutes.map(requireAdmin), ...adminPlaceMediaRoutes.map(requireAdmin)]);
    server = createServer(async (req, res) => {
      if (await handleAdminPlaceMedia(req, res)) return;
      return router(req, res);
    });
    await new Promise<void>((resolve) => server.listen(0, "127.0.0.1", () => resolve()));
    base = `http://127.0.0.1:${(server.address() as AddressInfo).port}`;
  }

  async function adminHeaders(username = "mock-operator") {
    const csrfResponse = await fetch(`${base}/api/v1/admin/auth/csrf`);
    expect(csrfResponse.status).toBe(204);
    const csrfCookie = csrfResponse.headers.getSetCookie()[0].split(";", 1)[0];
    const csrf = csrfCookie.slice("XSRF-TOKEN=".length);
    const response = await fetch(`${base}/api/v1/admin/auth/login`, {
      method: "POST",
      headers: { Cookie: csrfCookie, "X-XSRF-TOKEN": csrf, "Content-Type": "application/json" },
      body: JSON.stringify({ username, password: "mock-admin" }),
    });
    expect(response.status).toBe(200);
    await response.body?.cancel();
    const session = response.headers.getSetCookie()[0].split(";", 1)[0];
    const sessionHeaders = { Cookie: `${csrfCookie}; ${session}`, "X-XSRF-TOKEN": csrf };
    const headers = { ...sessionHeaders, "Content-Type": "application/json" };
    logouts.push(async () => {
      expect((await fetch(`${base}/api/v1/admin/auth/logout`, { method: "POST", headers })).status).toBe(204);
    });
    return { headers, sessionHeaders };
  }

  it("로그인한 관리자 세션에서 대표 사진을 올리고 등록한 장소에서 다시 조회한다", async () => {
    await up();
    const nativeFetch = globalThis.fetch;
    const cookies = new Map<string, string>();
    const requests: { method: string; path: string; status: number }[] = [];
    const putOptions: { credentials: RequestCredentials | undefined; sentCookie: boolean }[] = [];
    const presignedPath = "/api/v1/admin/media/presigned";
    let issued: { mediaId: string; uploadPath: string; uploadHeaders: Record<string, string> } | undefined;

    vi.stubGlobal("document", {
      get cookie() { return cookies.get("XSRF-TOKEN") ?? ""; },
    });
    vi.stubGlobal("fetch", async (input: string | URL, init?: RequestInit) => {
      const url = new URL(input, base);
      if (url.origin !== base) throw new Error("Mock 테스트는 루프백 요청만 허용합니다.");
      const headers = new Headers(init?.headers);
      if (init?.credentials === "include" && cookies.size) {
        headers.set("Cookie", [...cookies.values()].join("; "));
      }
      const method = init?.method ?? "GET";
      if (method === "PUT") putOptions.push({ credentials: init?.credentials, sentCookie: headers.has("Cookie") });
      const response = await nativeFetch(url, { ...init, headers, redirect: "error" });
      for (const setCookie of response.headers.getSetCookie()) {
        const pair = setCookie.split(";", 1)[0];
        cookies.set(pair.split("=", 1)[0], pair);
      }
      requests.push({ method, path: url.pathname, status: response.status });
      if (url.pathname === presignedPath && response.status === 201) {
        const { mediaId, uploadUrl, uploadHeaders } = await response.clone().json() as AdminMediaTicketDto;
        issued = { mediaId, uploadPath: new URL(uploadUrl, base).pathname, uploadHeaders };
      }
      return response;
    });

    await http.get("/admin/auth/csrf");
    await http.post("/admin/auth/login", { username: "mock-operator", password: "mock-admin" });
    try {
      const session = await http.get<{ role: string; sessionKey: string }>("/admin/auth/me");
      const subject = adminPlaceWriteSubject(session);
      expect(session.role).toBe("OPERATOR");
      if (!subject) throw new Error("로그인한 운영자의 쓰기 주체가 없습니다.");
      expect(subject === `admin:${session.sessionKey}`).toBe(true);

      const file = new File([new Uint8Array(tinyPng)], "place.png", { type: "image/png" });
      const stages = vi.fn();
      const image = await uploadAdminPlaceImage(file, subject, { current: null }, stages);
      const place = await adminPlaceApi.create({
        name: "Mock 사진 업로드 장소",
        address: "서울",
        category: "CAFE",
        location: { lat: 37.5, lng: 127 },
        businessHours: [],
        hoursExceptions: [],
        photo: { action: "set", mediaId: image.mediaId },
      });
      if (!issued) throw new Error("미디어 발급 응답이 없습니다.");
      expect(issued.uploadHeaders).toEqual({ "Content-Type": "image/png", "If-None-Match": "*" });
      expect(image).toMatchObject({ mediaId: issued.mediaId, contentType: file.type, sizeBytes: file.size });
      expect(place.imageUrl).toBe(image.url);
      expect((await adminPlaceApi.detail(place.id)).imageUrl).toBe(image.url);
      const photo = await fetch(image.url, { credentials: "omit" });
      expect(photo.headers.get("Content-Type")).toBe(file.type);
      expect(Buffer.from(await photo.arrayBuffer())).toEqual(tinyPng);
      expect(stages.mock.calls.flat()).toEqual(["presign", "put", "confirm"]);
      expect(putOptions).toEqual([{ credentials: "omit", sentCookie: false }]);
      expect(requests).toEqual([
        { method: "GET", path: "/api/v1/admin/auth/csrf", status: 204 },
        { method: "POST", path: "/api/v1/admin/auth/login", status: 200 },
        { method: "GET", path: "/api/v1/admin/auth/me", status: 200 },
        { method: "POST", path: presignedPath, status: 201 },
        { method: "PUT", path: issued.uploadPath, status: 200 },
        { method: "POST", path: `/api/v1/admin/media/${encodeURIComponent(issued.mediaId)}/confirm`, status: 200 },
        { method: "POST", path: "/api/v1/admin/places", status: 201 },
        { method: "GET", path: `/api/v1/admin/places/${encodeURIComponent(place.id)}`, status: 200 },
        { method: "GET", path: new URL(image.url, base).pathname, status: 200 },
      ]);
    } finally {
      await http.post("/admin/auth/logout");
    }
  });

  async function upload(body: Buffer, type: string, extra?: HeadersInit) {
    const response = await fetch(`${base}/api/v1/admin/places/mock-media`, {
      method: "POST",
      headers: { "Content-Type": type, ...extra },
      body: new Uint8Array(body),
    });
    const text = await response.text();
    return { status: response.status, json: text ? JSON.parse(text) : undefined };
  }

  it("올린 바이트를 같은 주소로 다시 받고 장소 등록에 쓸 수 있다", async () => {
    await up();
    const admin = await adminHeaders();
    const placesBefore = db.places.length;
    const savedBefore = db.savedPlaces.length;
    const pngUpload = await upload(png, "image/png", admin.sessionHeaders);
    const webpUpload = await upload(webp, "image/webp", admin.sessionHeaders);
    const jpegUpload = await upload(jpeg, "image/jpeg", admin.sessionHeaders);
    expect(pngUpload.status).toBe(201);
    expect(webpUpload.status).toBe(201);
    expect(jpegUpload.json.imageUrl).toMatch(/^\/api\/v1\/admin\/places\/mock-media\/[0-9a-f-]{36}$/);
    expect(jpegUpload.json.imageUrl).not.toBe(pngUpload.json.imageUrl);

    const image = await fetch(`${base}${jpegUpload.json.imageUrl}`);
    expect(image.headers.get("content-type")).toBe("image/jpeg");
    expect(Buffer.from(await image.arrayBuffer())).toEqual(jpeg);

    const created = await fetch(`${base}/api/v1/admin/places`, {
      method: "POST",
      headers: admin.headers,
      body: JSON.stringify({
        name: "사진 있는 장소",
        address: "서울",
        category: "CAFE",
        lat: 37.5,
        lng: 127,
        businessHours: [{ dayOfWeek: 1, openTime: 540, closeTime: 1320, closed: false }],
        hoursExceptions: [],
        imageUrl: jpegUpload.json.imageUrl,
      }),
    });
    expect(created.status).toBe(201);
    const detail = await created.json();
    expect(detail.sourceType).toBe("SYSTEM");
    expect(detail.visibility).toBe("PUBLIC");
    expect(detail.imageUrl).toBe(jpegUpload.json.imageUrl);
    const listed = await (await fetch(`${base}/api/v1/admin/places`, { headers: admin.headers })).json();
    expect(listed.some((place: { id: string; imageUrl: string }) => place.id === detail.id && place.imageUrl === jpegUpload.json.imageUrl)).toBe(true);
    const existing = await fetch(`${base}/api/v1/admin/places/11111111-1111-4111-8111-111111111111`, { headers: admin.headers });
    expect(existing.status).toBe(200);
    expect((await existing.json()).name).toBe("찜콩 카페");
    expect(db.places).toHaveLength(placesBefore);
    expect(db.savedPlaces).toHaveLength(savedBefore);
  });

  it("영업시간, 예외, 사진을 한 등록 요청으로 보내고 출처는 서버가 정한다", async () => {
    await up();
    const admin = await adminHeaders();
    const other = await adminHeaders("mock-super-admin");
    const ticketResponse = await fetch(`${base}/api/v1/admin/media/presigned`, {
      method: "POST", headers: admin.headers,
      body: JSON.stringify({ contentType: " IMAGE/PNG ", sizeBytes: tinyPng.length }),
    });
    expect(ticketResponse.status).toBe(201);
    const ticket = await ticketResponse.json();
    expect(ticket.mediaId).toMatch(/^[1-9][0-9]*$/);
    const confirm = (headers = admin.headers) => fetch(`${base}/api/v1/admin/media/${ticket.mediaId}/confirm`, { method: "POST", headers });
    const pending = await confirm();
    expect(pending.status).toBe(400);
    expect(await pending.json()).toMatchObject({ code: "MEDIA_NOT_UPLOADED" });
    const badUpload = new URL(ticket.uploadUrl, base);
    badUpload.searchParams.append("token", "invalid");
    expect((await fetch(badUpload, {
      method: "PUT", headers: ticket.uploadHeaders, body: new Uint8Array(tinyPng),
    })).status).toBe(403);
    const put = () => fetch(`${base}${ticket.uploadUrl}`, {
      method: "PUT", headers: ticket.uploadHeaders, body: new Uint8Array(tinyPng),
    });
    expect((await put()).status).toBe(200);
    expect((await put()).status).toBe(412);
    expect((await confirm(other.headers)).status).toBe(404);
    const confirmed = await confirm();
    expect(confirmed.status).toBe(200);
    const uploaded = await confirmed.json();
    expect(await (await confirm()).json()).toEqual(uploaded);
    expect(uploaded.mediaId).toBe(ticket.mediaId);
    const body = toAdminPlaceCreateRequest({
      name: "  관리자 등록 테스트 카페  ",
      address: " 서울 성동구 성수동 ",
      category: "CAFE",
      location: { lat: 37.5445, lng: 127.056 },
      businessHours: [
        { dayOfWeek: 1, closed: false, openTime: 540, closeTime: 1320 },
        { dayOfWeek: 0, closed: true, openTime: 0, closeTime: 0 },
        { dayOfWeek: 2, closed: false, openTime: 0, closeTime: 1440 },
        { dayOfWeek: 5, closed: false, openTime: 1080, closeTime: 1560 },
      ],
      hoursExceptions: [{ exceptionDate: "2026-12-25", closed: true, openTime: null, closeTime: null, note: "크리스마스 휴무" }],
      photo: { action: "set", mediaId: uploaded.mediaId },
    });
    expect(body).not.toHaveProperty("sourceType");
    expect(body).not.toHaveProperty("visibility");
    expect(body).not.toHaveProperty("imageUrl");
    expect(JSON.stringify(body)).not.toContain("blob:");
    expect(JSON.stringify(body)).not.toContain("data:");
    const before = await (await fetch(`${base}/api/v1/admin/places`, { headers: admin.headers })).json();
    const foreignLink = await fetch(`${base}/api/v1/admin/places`, {
      method: "POST", headers: other.headers, body: JSON.stringify(body),
    });
    expect(foreignLink.status).toBe(404);
    expect(await foreignLink.json()).toMatchObject({ code: "MEDIA_NOT_FOUND" });
    const legacyLink = await fetch(`${base}/api/v1/admin/places`, {
      method: "POST", headers: other.headers, body: JSON.stringify({ ...body, mediaId: undefined, imageUrl: uploaded.url }),
    });
    expect(legacyLink.status).toBe(400);
    const created = await fetch(`${base}/api/v1/admin/places`, {
      method: "POST",
      headers: admin.headers,
      body: JSON.stringify(body),
    });
    expect(created.status).toBe(201);
    const detail = await created.json();
    expect(detail.id).toMatch(/^[0-9a-f-]{36}$/);
    expect(detail.name).toBe("관리자 등록 테스트 카페");
    expect(detail.sourceType).toBe("SYSTEM");
    expect(detail.visibility).toBe("PUBLIC");
    expect(detail.businessHours).toEqual(body.businessHours);
    expect(detail.hoursExceptions).toEqual([{ exceptionDate: "2026-12-25", closed: true, openTime: null, closeTime: null, note: "크리스마스 휴무" }]);
    expect(detail.imageUrl).toBe(uploaded.url);
    const duplicateLink = await fetch(`${base}/api/v1/admin/places`, {
      method: "POST", headers: admin.headers, body: JSON.stringify(body),
    });
    expect(duplicateLink.status).toBe(409);
    expect(await duplicateLink.json()).toMatchObject({ code: "PLACE_IMAGE_ALREADY_LINKED" });
    const kept = await fetch(`${base}/api/v1/admin/places/${detail.id}`, {
      method: "PATCH", headers: admin.headers, body: JSON.stringify({ name: "사진 유지" }),
    });
    expect(kept.status).toBe(200);
    expect((await kept.json()).imageUrl).toBe(uploaded.url);
    const after = await (await fetch(`${base}/api/v1/admin/places`, { headers: admin.headers })).json();
    expect(after).toHaveLength(before.length + 1);
    expect(Buffer.from(await (await fetch(`${base}${detail.imageUrl}`)).arrayBuffer())).toEqual(tinyPng);
    const unlinked = await fetch(`${base}/api/v1/admin/places/${detail.id}`, {
      method: "PATCH", headers: admin.headers, body: JSON.stringify({ mediaId: null }),
    });
    expect((await unlinked.json()).imageUrl).toBeNull();
  });

  it("발급 요청의 JSON 정수 표기를 검증하고 파일 불일치는 confirm에서 실패 처리한다", async () => {
    await up();
    const admin = await adminHeaders();
    const issue = (body: string) => fetch(`${base}/api/v1/admin/media/presigned`, {
      method: "POST", headers: admin.headers, body,
    });
    for (const body of [
      '{"contentType":"image/png","sizeBytes":1.0}',
      '{"contentType":"image/png","sizeBytes":1,"owner":"other"}',
    ]) {
      const rejected = await issue(body);
      expect(rejected.status).toBe(400);
      expect(await rejected.json()).toMatchObject({ status: 400, code: "INVALID_INPUT" });
    }
    const response = await issue('{"contentType":"image/png","sizeBytes":1}');
    expect(response.status).toBe(201);
    const ticket = await response.json() as AdminMediaTicketDto;
    expect((await fetch(new URL(ticket.uploadUrl, base), {
      method: "PUT", headers: ticket.uploadHeaders, body: new Uint8Array([0]),
    })).status).toBe(200);
    const confirm = () => fetch(`${base}/api/v1/admin/media/${ticket.mediaId}/confirm`, {
      method: "POST", headers: admin.headers,
    });
    const mismatch = await confirm();
    expect(mismatch.status).toBe(400);
    expect(await mismatch.json()).toMatchObject({ code: "MEDIA_FILE_MISMATCH" });
    const failed = await confirm();
    expect(failed.status).toBe(409);
    expect(await failed.json()).toMatchObject({ code: "MEDIA_UPLOAD_FAILED" });
  });

  it("형식, 빈 파일, 용량, 없는 사진을 거부한다", async () => {
    await up();
    const admin = await adminHeaders();
    expect((await upload(jpeg, "image/png", admin.sessionHeaders)).status).toBe(400);
    expect((await upload(Buffer.alloc(0), "image/jpeg", admin.sessionHeaders)).status).toBe(400);
    expect((await upload(Buffer.from([0x00, 0x01]), "image/jpeg", admin.sessionHeaders)).status).toBe(400);
    const tooBig = Buffer.alloc(10 * 1024 * 1024 + 1);
    tooBig[0] = 0xff;
    tooBig[1] = 0xd8;
    tooBig[2] = 0xff;
    expect((await upload(tooBig, "image/jpeg", admin.sessionHeaders)).status).toBe(400);
    const exact = Buffer.alloc(10 * 1024 * 1024);
    exact[0] = 0xff;
    exact[1] = 0xd8;
    exact[2] = 0xff;
    expect((await upload(exact, "image/jpeg", admin.sessionHeaders)).status).toBe(201);
    expect((await fetch(`${base}/api/v1/admin/places/mock-media/not-a-uuid`)).status).toBe(404);
    expect((await fetch(`${base}/api/v1/admin/places/mock-media/00000000-0000-4000-8000-000000000099`)).status).toBe(404);
  });
});
