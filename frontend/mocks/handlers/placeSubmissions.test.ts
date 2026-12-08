import { randomUUID } from "node:crypto";
import { createServer, type Server } from "node:http";
import type { AddressInfo } from "node:net";
import { afterAll, beforeAll, describe, expect, it } from "vitest";
import { db, findPlace } from "../db.ts";
import { ALLEY_PLACE_ID } from "../fixtures/places.ts";
import { createRouter } from "../router.ts";
import { adminAuthRoutes } from "./adminAuth.ts";
import { authRoutes } from "./auth.ts";
import { myPlaceRoutes } from "./myPlaces.ts";
import { canSubmitPlace, placeSubmissionRoutes } from "./placeSubmissions.ts";
import { placeRoutes } from "./places.ts";

const memberPath = "/place-submissions";
const adminPath = "/admin/place-submissions";
const body = { name: "  벤치  ", category: " PARK ", description: "  " };
const rawRoutes = [...authRoutes, ...adminAuthRoutes, ...myPlaceRoutes, ...placeSubmissionRoutes, ...placeRoutes];

type Session = Map<string, string>;
const guest = new Map<string, string>();
let server: Server;
let api: string;
let member: Session;
let other: Session;
let admin: Session;

async function request(path: string, { method = "GET", data, session = guest, csrf = true }: {
  method?: string; data?: unknown; session?: Session; csrf?: boolean;
} = {}) {
  const headers = new Headers();
  headers.set("cookie", [...session].map(([name, value]) => name + "=" + value).join("; "));
  if (csrf && session.has("XSRF-TOKEN")) headers.set("x-xsrf-token", session.get("XSRF-TOKEN")!);
  if (data !== undefined) headers.set("content-type", "application/json");
  const res = await fetch(api + path, { method, headers, body: JSON.stringify(data), redirect: "manual" });
  if (session !== guest) {
    for (const cookie of res.headers.getSetCookie()) {
      const pair = cookie.split(";")[0];
      const index = pair.indexOf("=");
      session.set(pair.slice(0, index), pair.slice(index + 1));
    }
  }
  const text = await res.text();
  return { status: res.status, data: res.headers.get("content-type")?.includes("json") ? JSON.parse(text) : text };
}

async function memberLogin(provider: string, encodedLogin: string) {
  const session: Session = new Map();
  const start = await request("/auth/oauth2/authorization/" + provider, { session });
  const match = [...String(start.data).matchAll(/href="([^"]+)"/g)].find((part) => part[1].includes(encodedLogin));
  expect(match).toBeDefined();
  expect((await request(match![1].replace("/api/v1", ""), { session })).status).toBe(302);
  expect(session.has("pickong_at")).toBe(true);
  return session;
}

const post = (path: string, data: unknown, session: Session, csrf = true) =>
  request(path, { method: "POST", data, session, csrf });
const submit = (sourcePlaceId: string, data = {}, session = member) =>
  post(memberPath, { ...body, sourcePlaceId, ...data }, session);
const detail = (id: string) => request(adminPath + "/" + id, { session: admin });
const review = (id: string, action: string, data?: unknown) => post(adminPath + "/" + id + "/" + action, data, admin);
const saved = async () => (await request("/saved-places", { session: member })).data as {
  id: string; place: { id: string }; canSubmitPlace: boolean; submissionStatus?: string; submissionRejectReason?: string;
}[];
const eligible = async (id: string) => (await saved()).find((row) => row.place.id === id)?.canSubmitPlace;
const statusOf = async (id: string) => (await saved()).find((row) => row.place.id === id)?.submissionStatus;
const rejectReasonOf = async (id: string) => (await saved()).find((row) => row.place.id === id)?.submissionRejectReason;
const expectError = (response: Awaited<ReturnType<typeof request>>, status: number, code: string) =>
  expect(response).toMatchObject({ status, data: { status, code, message: expect.any(String) } });

async function createPlace() {
  const response = await post("/places", { name: "직접 추가한 장소", category: "PARK", lat: 37.55, lng: 127.02 }, member);
  expect(response.status).toBe(201);
  return response.data.id as string;
}

beforeAll(async () => {
  server = createServer(createRouter(rawRoutes.map((route) => ({ ...route, delay: 0 }))));
  await new Promise<void>((resolve) => server.listen(0, "127.0.0.1", resolve));
  api = "http://127.0.0.1:" + (server.address() as AddressInfo).port + "/api/v1";
  member = await memberLogin("kakao", "kakao-seoyeon");
  other = await memberLogin("google", "google-jimin");
  admin = new Map();
  await request("/admin/auth/csrf", { session: admin });
  expect((await post("/admin/auth/login", { username: "mock-operator", password: "mock-admin" }, admin)).status).toBe(200);
  await post(memberPath, body, member);
  await post(memberPath, body, other);
});
afterAll(async () => {
  await new Promise<void>((resolve, reject) => server.close((error) => error ? reject(error) : resolve()));
});

describe("회원 장소 제보 Mock 계약", () => {
  it("실제 Mock 인증과 CSRF를 적용하고 회원 권한으로는 관리자 API를 열지 않는다", async () => {
    expectError(await post(memberPath, body, new Map(), false), 403, "INVALID_CSRF_TOKEN");
    expectError(await post(memberPath, body, new Map([["XSRF-TOKEN", "test-csrf"]])), 401, "UNAUTHORIZED");
    expectError(await post(memberPath, body, member, false), 403, "INVALID_CSRF_TOKEN");
    expectError(await request(adminPath), 401, "UNAUTHORIZED");
    expectError(await request(adminPath, { session: member }), 403, "FORBIDDEN");
    expectError(await post(adminPath + "/ps-1/approve", undefined, admin, false), 403, "INVALID_CSRF_TOKEN");
  });

  it("본인 CUSTOM/PRIVATE에만 목록 자격을 제공한다", async () => {
    expect(await eligible(ALLEY_PLACE_ID)).toBe(true);
    expect((await saved()).some((row) => !row.canSubmitPlace)).toBe(true);
    expect((await request("/saved-places")).data.every((row: { canSubmitPlace: boolean }) => !row.canSubmitPlace)).toBe(true);
    const source = findPlace(ALLEY_PLACE_ID)!;
    expect(canSubmitPlace(source, "u-jimin")).toBe(false);
    expect(canSubmitPlace({ ...source, isCustom: false }, "u-seoyeon")).toBe(false);
    expect(canSubmitPlace({ ...source, visibility: "PUBLIC" }, "u-seoyeon")).toBe(false);
    expect(canSubmitPlace(undefined, "u-seoyeon")).toBe(false);
    expectError(await submit(ALLEY_PLACE_ID, {}, other), 404, "PLACE_NOT_FOUND");
    expectError(await submit(randomUUID()), 404, "PLACE_NOT_FOUND");
    const system = { ...source, id: randomUUID(), isCustom: false, ownerId: null, visibility: "PUBLIC" as const };
    db.places.push(system);
    expectError(await submit(system.id), 404, "PLACE_NOT_FOUND");
  });

  it("UUID, Unicode 길이, 카테고리와 원본 좌표를 검증한다", async () => {
    expectError(await post(memberPath, { ...body, lat: 37.5, lng: 127 }, member), 400, "INVALID_INPUT");
    expectError(await submit("x"), 400, "INVALID_INPUT");
    expectError(await submit(ALLEY_PLACE_ID, { name: "  " }), 400, "SUBMISSION_NAME_REQUIRED");
    expectError(await submit(ALLEY_PLACE_ID, { name: "🌲".repeat(41) }), 400, "NAME_TOO_LONG");
    expectError(await submit(ALLEY_PLACE_ID, { category: "" }), 400, "CATEGORY_REQUIRED");
    expectError(await submit(ALLEY_PLACE_ID, { category: "INVALID" }), 400, "INVALID_CATEGORY");
    expectError(await submit(ALLEY_PLACE_ID, { description: "🌲".repeat(201) }), 400, "DESCRIPTION_TOO_LONG");
    const id = await createPlace();
    findPlace(id)!.lat = 91;
    expectError(await submit(id), 400, "INVALID_COORDINATES");
    expect((await submit(ALLEY_PLACE_ID, { name: "🌲".repeat(40), description: "🌲".repeat(200) })).status).toBe(201);
  });

  it("201 스냅샷을 관리자와 공유하며, 원본 수정·삭제 뒤에도 지킨다", async () => {
    const id = await createPlace();
    const source = { ...findPlace(id)! };
    const response = await submit(id.toUpperCase(), {
      lat: 0, lng: 0, address: "조작 주소", imageUrl: "blob:private", memo: "개인 메모", submitterId: "u-jimin",
    });
    expect(response).toMatchObject({ status: 201, data: {
      name: "벤치", category: "PARK", description: null, address: source.address, lat: source.lat,
      lng: source.lng, status: "PENDING", imageUrl: null, placeId: null, reviewedAt: null,
      rejectReason: null, submitter: { id: "u-seoyeon" },
    } });
    expect(response.data).not.toHaveProperty("sourcePlaceId");
    expect(response.data).not.toHaveProperty("memo");
    expect(await eligible(id)).toBe(false);
    expect((await request(adminPath, { session: admin })).data).toContainEqual(response.data);
    expect((await request("/places/" + id, { method: "PATCH", data: { name: "수정된 이름" }, session: member })).status).toBe(200);
    expect((await request("/places/" + id, { method: "DELETE", session: member })).status).toBe(204);
    expect(await eligible(id)).toBeUndefined();
    expect((await detail(response.data.id)).data).toEqual(response.data);
  });

  it("동시 접수 중 하나만 성공하고, 반려 이력을 남겨 재제보를 허용한다", async () => {
    const id = await createPlace();
    expect(await statusOf(id)).toBeUndefined();
    const results = await Promise.all([submit(id), submit(id)]);
    expect(results.map((result) => result.status).sort()).toEqual([201, 409]);
    expectError(results.find((result) => result.status === 409)!, 409, "PLACE_SUBMISSION_ALREADY_EXISTS");
    const entry = results.find((result) => result.status === 201)!.data;
    expect(await statusOf(id)).toBe("PENDING");
    expectError(await review(entry.id, "reject", { reason: " " }), 400, "REJECT_REASON_REQUIRED");
    expectError(await review(entry.id, "reject", { reason: "🌲".repeat(201) }), 400, "REJECT_REASON_TOO_LONG");
    expect((await review(entry.id, "reject", { reason: "  정보 부족  " })).data).toMatchObject({
      status: "REJECTED", placeId: null, rejectReason: "정보 부족", reviewedAt: expect.any(String),
    });
    expectError(await review(entry.id, "approve"), 409, "ALREADY_REVIEWED");
    expect(await eligible(id)).toBe(true);
    expect(await statusOf(id)).toBe("REJECTED");
    expect(await rejectReasonOf(id)).toBe("정보 부족");
    expect((await submit(id)).status).toBe(201);
    // 반려 이력이 있어도 가장 최근 제보의 상태를 보여 주고, 지난 반려 사유는 빼 줍니다 (#519)
    expect(await statusOf(id)).toBe("PENDING");
    expect(await rejectReasonOf(id)).toBeUndefined();
    expect((await detail(entry.id)).data.status).toBe("REJECTED");
  });

  it("장소 상세의 저장 기록에도 목록과 같은 제보 정보를 붙인다 (#524)", async () => {
    const id = await createPlace();
    const savedOf = async () => (await request("/places/" + id, { session: member })).data.saved;
    expect(await savedOf()).toMatchObject({ canSubmitPlace: true });
    expect((await savedOf()).submissionStatus).toBeUndefined();
    const { data: entry } = await submit(id);
    expect(await savedOf()).toMatchObject({ canSubmitPlace: false, submissionStatus: "PENDING" });
    await review(entry.id, "reject", { reason: "위치가 달라요" });
    expect(await savedOf()).toMatchObject({
      canSubmitPlace: true, submissionStatus: "REJECTED", submissionRejectReason: "위치가 달라요",
    });
  });

  it("별도 SYSTEM/PUBLIC 장소를 승인하고 두 지도 조회에 표시하며 개인 데이터는 보존한다", async () => {
    const id = await createPlace();
    const savedRow = db.savedPlaces.find((row) => row.placeId === id)!;
    savedRow.memo = "개인 메모";
    savedRow.visitStatus = "VISITED";
    savedRow.collectionIds.push("c-photo");
    savedRow.photo = { id: "private-photo", mediaId: 7, url: "/private-photo.jpg", createdAt: savedRow.savedAt };
    const rowsBefore = structuredClone(db.savedPlaces);
    const original = structuredClone(findPlace(id));
    const { data: entry } = await submit(id);
    const approved = await review(entry.id, "approve");
    expect(approved).toMatchObject({ status: 200, data: {
      status: "APPROVED", placeId: expect.stringMatching(/^[a-f0-9-]{36}$/), reviewedAt: expect.any(String), rejectReason: null,
    } });
    expect(approved.data.placeId).not.toBe(id);
    expect(await statusOf(id)).toBe("APPROVED");
    expect(findPlace(approved.data.placeId)).toMatchObject({
      name: entry.name, isCustom: false, ownerId: null, visibility: "PUBLIC", imageUrl: null,
    });
    expect(findPlace(id)).toEqual(original);
    expect(db.savedPlaces).toEqual(rowsBefore);
    const bbox = "/places?bbox=127.019,37.549,127.021,37.551&category=PARK&cluster=false";
    for (const query of ["", "&system=true"]) {
      const { data } = await request(bbox + query);
      expect(data.places).toContainEqual(expect.objectContaining({ id: approved.data.placeId, isCustom: false }));
      expect(data.places).not.toContainEqual(expect.objectContaining({ id }));
    }
    expect(await eligible(id)).toBe(false);
    expectError(await submit(id), 409, "PLACE_SUBMISSION_ALREADY_EXISTS");
    expectError(await review(entry.id, "reject", { reason: "재심사" }), 409, "ALREADY_REVIEWED");
  });

  it("과거 승인 fixture를 유지하고 기존 대기 fixture에도 새 승인 규칙을 적용한다", async () => {
    const { data: legacy } = await detail("ps-6");
    expect(legacy.status).toBe("APPROVED");
    expect(findPlace(legacy.placeId)).toMatchObject({ isCustom: true, visibility: "PUBLIC" });
    const { data: reviewed } = await review("ps-1", "approve");
    expect(findPlace(reviewed.placeId)).toMatchObject({ isCustom: false, visibility: "PUBLIC", ownerId: null });
  });
});
