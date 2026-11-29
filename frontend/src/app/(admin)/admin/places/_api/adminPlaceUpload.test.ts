import { afterEach, describe, expect, it, vi } from "vitest";
import { adminPlaceApi } from "./adminPlaceApi";
import { uploadAdminPlaceImage } from "./adminPlaceUpload";
import type { AdminPlaceUploadCache } from "../_lib/uploadCache";

const mediaId = "9223372036854775807";
const signed = "https://storage.example.invalid/photo?test-signature=fixture";
const file = new File(["png"], "photo.png", { type: "image/png", lastModified: 42 });
const ticket = { mediaId, uploadUrl: signed, uploadHeaders: { "Content-Type": "image/png", "If-None-Match": "*" } };
const confirmed = { mediaId, url: "https://cdn.example.invalid/photo.png", contentType: "image/png", sizeBytes: 3 };
const json = (value: unknown, status = 200) => new Response(JSON.stringify(value), { status });
const confirmPath = `/api/v1/admin/media/${mediaId}/confirm`;
const form = { name: "장소", address: "주소", category: "CAFE", location: { lat: 0, lng: 0 }, businessHours: [], hoursExceptions: [] };

function stub(...responses: (() => Response | Promise<Response>)[]) {
  const fetchMock = vi.fn<(input: string, init?: RequestInit) => Promise<Response>>().mockImplementation(() => {
    const response = responses.shift();
    if (!response) throw new Error("Unexpected request");
    return Promise.resolve().then(response);
  });
  vi.stubGlobal("fetch", fetchMock);
  vi.stubGlobal("document", { cookie: "XSRF-TOKEN=test-token" });
  return fetchMock;
}

afterEach(() => vi.unstubAllGlobals());

describe("관리자 사진 실제 API 계약", () => {
  it("발급·PUT·확인 뒤에만 문자열 ID로 장소를 저장하고 PUT에는 인증을 전달하지 않습니다", async () => {
    const fetchMock = stub(() => json(ticket, 201), () => new Response(null, { status: 200 }), () => json(confirmed),
      () => json({ id: "place", sourceType: "SYSTEM", imageUrl: confirmed.url }, 201));
    const cache: AdminPlaceUploadCache = { current: null };
    const stages = vi.fn();
    const image = await uploadAdminPlaceImage(file, "admin:session-a", cache, stages);
    await adminPlaceApi.create({ ...form, photo: { action: "set", mediaId: image.mediaId } });
    expect(fetchMock.mock.calls.map(([path]) => path)).toEqual(["/api/v1/admin/media/presigned", signed, confirmPath, "/api/v1/admin/places"]);
    expect(fetchMock.mock.calls[0][1]).toMatchObject({ method: "POST", credentials: "include",
      headers: { "X-XSRF-TOKEN": "test-token" }, body: JSON.stringify({ contentType: "image/png", sizeBytes: 3 }) });
    const put = fetchMock.mock.calls[1][1];
    expect(put).toMatchObject({ method: "PUT", credentials: "omit", body: file, redirect: "error" });
    expect(Object.fromEntries(new Headers(put?.headers))).toEqual({ "content-type": "image/png", "if-none-match": "*" });
    expect(fetchMock.mock.calls[2][1]).toMatchObject({ method: "POST", credentials: "include", body: undefined,
      headers: { "X-XSRF-TOKEN": "test-token" } });
    expect(JSON.parse(String(fetchMock.mock.calls[3][1]?.body))).toMatchObject({ mediaId, lat: 0, lng: 0 });
    expect(JSON.parse(String(fetchMock.mock.calls[3][1]?.body))).not.toHaveProperty("imageUrl");
    expect(stages.mock.calls.flat()).toEqual(["presign", "put", "confirm"]);
    expect(cache.current?.confirmed).toEqual(confirmed);
    expect(cache.current).not.toHaveProperty("uploadUrl");
  });

  it.each([412, "lost"] as const)("PUT %s 뒤 확인에 성공하면 같은 ID를 사용합니다", async (failure) => {
    const fetchMock = stub(() => json(ticket), () => {
      if (failure === "lost") throw new TypeError("network");
      return new Response(null, { status: 412 });
    }, () => json(confirmed));
    await expect(uploadAdminPlaceImage(file, "a", { current: null }, vi.fn())).resolves.toEqual(confirmed);
    expect(fetchMock.mock.calls[2][0]).toBe(confirmPath);
  });

  it("Confirm 일시 장애에는 같은 ID를 재확인하고, 저장 실패 시 확인 결과를 재사용합니다", async () => {
    const fetchMock = stub(() => json(ticket), () => new Response(null), () => json({ code: "MEDIA_STORAGE_UNAVAILABLE" }, 503),
      () => json(confirmed), () => json({ code: "INTERNAL" }, 500), () => json({ id: "place", sourceType: "SYSTEM" }, 201));
    const cache: AdminPlaceUploadCache = { current: null };
    const save = async () => {
      const image = await uploadAdminPlaceImage(file, "a", cache, vi.fn());
      return adminPlaceApi.create({ ...form, photo: { action: "set", mediaId: image.mediaId } });
    };
    await expect(save()).rejects.toMatchObject({ code: "MEDIA_STORAGE_UNAVAILABLE" });
    expect(fetchMock).toHaveBeenCalledTimes(3);
    await expect(save()).rejects.toMatchObject({ status: 500 });
    await expect(save()).resolves.toMatchObject({ id: "place" });
    expect(fetchMock.mock.calls.map(([url]) => url)).toEqual(["/api/v1/admin/media/presigned", signed, confirmPath, confirmPath,
      "/api/v1/admin/places", "/api/v1/admin/places"]);
  });

  it("실패한 확인을 버리고, 같은 메타데이터라도 다른 File 또는 주체는 새 티켓을 발급합니다", async () => {
    const fetchMock = stub(() => json({ code: "MEDIA_UPLOAD_FAILED" }, 409),
      () => json(ticket), () => new Response(null), () => json(confirmed),
      () => json(ticket), () => new Response(null), () => json(confirmed),
      () => json(ticket), () => new Response(null), () => json(confirmed));
    const cache: AdminPlaceUploadCache = { current: { file, subject: "a", mediaId } };
    await expect(uploadAdminPlaceImage(file, "a", cache, vi.fn())).rejects.toMatchObject({ code: "MEDIA_UPLOAD_FAILED" });
    expect(cache.current).toBeNull();
    await uploadAdminPlaceImage(file, "a", cache, vi.fn());
    const otherFile = new File(["abc"], "photo.png", { type: "image/png", lastModified: 42 });
    await uploadAdminPlaceImage(otherFile, "a", cache, vi.fn());
    await uploadAdminPlaceImage(otherFile, "b", cache, vi.fn());
    expect(fetchMock.mock.calls.filter(([url]) => url.endsWith("/presigned"))).toHaveLength(3);
  });

  it.each([
    new File(["bad"], "file.gif", { type: "image/gif" }),
    new File([], "empty.png", { type: "image/png" }),
    new File([new Uint8Array(10 * 1024 * 1024 + 1)], "huge.png", { type: "image/png" }),
  ])("잘못된 파일은 발급 요청도 보내지 않습니다", async (bad) => {
    const fetchMock = stub();
    await expect(uploadAdminPlaceImage(bad, "a", { current: null }, vi.fn())).rejects.toMatchObject({ code: "MEDIA_INVALID_FILE" });
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it("발급 오류, 잘못된 추가 헤더, 명확한 PUT 실패는 장소 저장을 시도하지 않습니다", async () => {
    const fetchMock = stub(() => json({ code: "MEDIA_STORAGE_UNAVAILABLE" }, 503),
      () => json({ ...ticket, uploadHeaders: { ...ticket.uploadHeaders, Authorization: "fixture" } }),
      () => json(ticket), () => new Response(null, { status: 403 }));
    const cache: AdminPlaceUploadCache = { current: null };
    await expect(uploadAdminPlaceImage(file, "a", cache, vi.fn())).rejects.toMatchObject({ code: "MEDIA_STORAGE_UNAVAILABLE" });
    await expect(uploadAdminPlaceImage(file, "a", cache, vi.fn())).rejects.toMatchObject({ code: "MEDIA_INVALID_RESPONSE" });
    await expect(uploadAdminPlaceImage(file, "a", cache, vi.fn())).rejects.toMatchObject({ code: "MEDIA_PUT_FAILED" });
    expect(fetchMock.mock.calls.map(([path]) => path)).toEqual(Array(3).fill("/api/v1/admin/media/presigned").concat(signed));
    expect(cache.current).toBeNull();
  });
});
