import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { adminPlaceApi } from "./adminPlaceApi";
import { uploadAdminPlaceImage } from "./adminPlaceUpload";
import type { AdminPlaceUploadCache } from "../_lib/uploadCache";
import { adminPlaceWriteSubject } from "../_lib/writeAccess";
import { isAdminPlaceMediaId } from "../_lib/models";
import { adminPlaceWriteErrorMessage } from "../_lib/saveError";
import { ImagePrepareError } from "@/shared/lib/image";

// 브라우저 canvas가 없는 테스트 환경: 압축(prepareImage)은 기본으로 원본을 그대로 돌려줌. 압축본을 쓰는지는 아래 테스트에서 따로 확인
const prepareImage = vi.hoisted(() => vi.fn(async (file: Blob) => file));
vi.mock("@/shared/lib/image", async (importOriginal) => ({
  ...(await importOriginal<typeof import("@/shared/lib/image")>()),
  prepareImage,
}));

const mediaId = "9223372036854775807";
const endpointSetting = "NEXT_PUBLIC_ADMIN_MEDIA_UPLOAD_ENDPOINT";
const endpoint = "https://project-ref.storage.supabase.co/storage/v1/s3";
const signedQuery = new URLSearchParams({
  "X-Amz-Algorithm": "AWS4-HMAC-SHA256",
  "X-Amz-Credential": "fixture/20261130/ap-northeast-2/s3/aws4_request",
  "X-Amz-Date": "20261130T000000Z",
  "X-Amz-Expires": "300",
  "X-Amz-SignedHeaders": "content-length;content-type;host;if-none-match",
  "X-Amz-Signature": "0".repeat(64),
});
const signed = `${endpoint}/public-images/admin-places/10000000-0000-4000-8000-000000000000.png?${signedQuery}`;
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

beforeEach(() => vi.stubEnv(endpointSetting, endpoint));
afterEach(() => {
  vi.unstubAllGlobals();
  vi.unstubAllEnvs();
  prepareImage.mockClear();
});

describe("같은 출처 업로드 주소(로컬 mock 서버)의 발급 응답", () => {
  it("관리자 쓰기 주체로 같은 출처 업로드 주소의 PUT과 confirm을 처리합니다", async () => {
    vi.stubEnv(endpointSetting, undefined);
    const bytes = Buffer.from(
      "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAIAAACQd1PeAAAADElEQVR4nGNgYGAAAAAEAAH2FzhVAAAAAElFTkSuQmCC",
      "base64",
    );
    const photo = new File([new Uint8Array(bytes)], "photo.png", { type: "image/png" });
    const subject = adminPlaceWriteSubject({ role: "OPERATOR", sessionKey: "session-key" });
    if (!subject) throw new Error("운영자의 쓰기 주체가 없습니다.");

    // 업로드 주소 설정이 없을 때 서버(로컬 mock)가 주는 같은 출처 발급 응답
    const mockTicket = {
      mediaId: "1",
      uploadUrl: `/api/v1/admin/media/1/upload?token=${"a".repeat(43)}`,
      uploadHeaders: { "Content-Type": photo.type, "If-None-Match": "*" },
    };
    const result = {
      mediaId: mockTicket.mediaId, url: "/images/place.png", contentType: photo.type, sizeBytes: photo.size,
    };
    const fetchMock = stub(() => json(mockTicket, 201), () => new Response(null, { status: 200 }), () => json(result));
    const stages = vi.fn();

    await expect(uploadAdminPlaceImage(photo, subject, { current: null }, stages))
      .resolves.toEqual(result);
    expect(stages.mock.calls.flat()).toEqual(["presign", "put", "confirm"]);
    expect(fetchMock.mock.calls.map(([path]) => path.split("?", 1)[0])).toEqual([
      "/api/v1/admin/media/presigned",
      `/api/v1/admin/media/${mockTicket.mediaId}/upload`,
      `/api/v1/admin/media/${encodeURIComponent(mockTicket.mediaId)}/confirm`,
    ]);
    expect(fetchMock.mock.calls[1][0] === mockTicket.uploadUrl).toBe(true);
    expect(fetchMock.mock.calls[1][1]).toMatchObject({ method: "PUT", credentials: "omit", body: photo });
  });
});

it("양의 Long 문자열 ID만 통과합니다", () => {
  expect(["1", "9007199254740993", mediaId].every(isAdminPlaceMediaId)).toBe(true);
  expect(["0", "-1", "+1", "01", "1.0", " 1", "1\n", "9223372036854775808", 1, "mock-id"].some(isAdminPlaceMediaId)).toBe(false);
});

it("발급 응답의 외부 호스트 또는 동일 출처 업로드 경로가 잘못되면 PUT을 보내지 않습니다", async () => {
  const urls = [
    signed.replace(".storage.supabase.co", ".example.invalid"),
    signed.replace("/storage/v1/s3/", "/storage/v1/other/"),
    signed.replace("/admin-places/", "/feeds/"),
    "//example.invalid/photo",
    "/api/v1/admin/media/1/upload?token=" + "a".repeat(43),
    `/api/v1/admin/media/${mediaId}/upload?token=${"a".repeat(43)}&token=${"b".repeat(43)}`,
  ];
  const fetchMock = stub(...urls.map((uploadUrl) => () => json({ ...ticket, uploadUrl }, 201)));
  for (let index = 0; index < urls.length; index++) {
    await expect(uploadAdminPlaceImage(file, "admin:session-a", { current: null }, vi.fn()))
      .rejects.toMatchObject({ code: "MEDIA_INVALID_RESPONSE" });
  }
  expect(fetchMock.mock.calls.map(([url]) => url)).toEqual(urls.map(() => "/api/v1/admin/media/presigned"));
});

describe("관리자 사진 실제 API 계약", () => {
  it("서명 형식이 맞아도 다른 프로젝트(저장소 주소)는 PUT 전에 거부한다", async () => {
    const uploadUrl = signed.replace("project-ref", "other-project");
    const fetchMock = stub(() => json({ ...ticket, uploadUrl }, 201));
    await expect(uploadAdminPlaceImage(file, "admin:session-a", { current: null }, vi.fn()))
      .rejects.toMatchObject({ code: "MEDIA_INVALID_RESPONSE" });
    expect(fetchMock).toHaveBeenCalledTimes(1);
  });

  it("실제 PUT origin 설정 누락 또는 오류를 관리자에게 알리고 파일을 전송하지 않는다", async () => {
    const expected = "사진 업로드 주소가 설정되지 않았어요. 관리자에게 문의해 주세요.";
    for (const invalid of [undefined, "", "http://example.invalid", endpoint + "/", `${endpoint}?x=1`, signed]) {
      vi.stubEnv(endpointSetting, invalid);
      const fetchMock = stub(() => json(ticket, 201));
      const result = uploadAdminPlaceImage(file, "admin:session-a", { current: null }, vi.fn());
      await expect(result).rejects.toMatchObject({ code: "MEDIA_UPLOAD_ORIGIN_UNCONFIGURED", status: 503 });
      const cause: unknown = await result.catch((error) => error);
      expect(adminPlaceWriteErrorMessage("create", "presign", cause)).toContain(expected);
      expect(fetchMock).toHaveBeenCalledTimes(1);
    }
  });

  it("제어 문자가 든 발급 헤더는 MEDIA_INVALID_RESPONSE로 거부한다", async () => {
    const fetchMock = stub(() => json({
      ...ticket, uploadHeaders: { ...ticket.uploadHeaders, "Content-Type": "image/png\ninvalid" },
    }, 201));
    await expect(uploadAdminPlaceImage(file, "admin:session-a", { current: null }, vi.fn()))
      .rejects.toMatchObject({ code: "MEDIA_INVALID_RESPONSE" });
    expect(fetchMock).toHaveBeenCalledTimes(1);
  });

  it("S3 서명에 필수 쿼리가 없거나 중복되면 파일을 전송하지 않는다", async () => {
    const missing = new URL(signed);
    missing.searchParams.delete("X-Amz-Credential");
    const duplicate = new URL(signed);
    duplicate.searchParams.append("X-Amz-Algorithm", "AWS4-HMAC-SHA256");
    const fetchMock = stub(...[missing, duplicate].map((url) => () => json({ ...ticket, uploadUrl: url.href }, 201)));
    for (let attempt = 0; attempt < 2; attempt++) {
      await expect(uploadAdminPlaceImage(file, "admin:session-a", { current: null }, vi.fn()))
        .rejects.toMatchObject({ code: "MEDIA_INVALID_RESPONSE" });
    }
    expect(fetchMock.mock.calls.map(([path]) => path)).toEqual(Array(2).fill("/api/v1/admin/media/presigned"));
  });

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

describe("관리자 사진 압축 (저장소 버킷 최대 1MB)", () => {
  const compressed = new Blob([new Uint8Array(2)], { type: "image/webp" });
  const webpTicket = { ...ticket, uploadHeaders: { "Content-Type": "image/webp", "If-None-Match": "*" } };
  const webpConfirmed = { ...confirmed, contentType: "image/webp", sizeBytes: compressed.size };

  it("원본 대신 압축본의 형식 · 크기로 발급받고, 압축본을 PUT하고, 압축본 기준으로 확인한다", async () => {
    prepareImage.mockResolvedValueOnce(compressed);
    const fetchMock = stub(() => json(webpTicket, 201), () => new Response(null, { status: 200 }), () => json(webpConfirmed));
    const stages = vi.fn();

    await expect(uploadAdminPlaceImage(file, "admin:session-a", { current: null }, stages)).resolves.toEqual(webpConfirmed);
    expect(prepareImage).toHaveBeenCalledWith(file);
    expect(JSON.parse(String(fetchMock.mock.calls[0][1]?.body))).toEqual({ contentType: "image/webp", sizeBytes: 2 });
    expect(fetchMock.mock.calls[1][1]?.body).toBe(compressed);
    expect(stages.mock.calls.flat()).toEqual(["presign", "put", "confirm"]);
  });

  it("다시 시도하면 처음 압축본을 그대로 써서 다시 압축하지 않는다", async () => {
    prepareImage.mockResolvedValueOnce(compressed);
    const fetchMock = stub(() => json(webpTicket, 201), () => new Response(null, { status: 200 }),
      () => json({ code: "MEDIA_STORAGE_UNAVAILABLE" }, 503), () => json(webpConfirmed));
    const cache: AdminPlaceUploadCache = { current: null };

    await expect(uploadAdminPlaceImage(file, "a", cache, vi.fn())).rejects.toMatchObject({ code: "MEDIA_STORAGE_UNAVAILABLE" });
    expect(cache.current?.upload).toBe(compressed);
    await expect(uploadAdminPlaceImage(file, "a", cache, vi.fn())).resolves.toEqual(webpConfirmed);
    expect(prepareImage).toHaveBeenCalledTimes(1);
    expect(fetchMock.mock.calls.map(([url]) => url)).toEqual(["/api/v1/admin/media/presigned", signed, confirmPath, confirmPath]);
  });

  it("압축하지 못하면 요청을 보내지 않고 그 이유를 안내한다", async () => {
    const failure = new ImagePrepareError("이 사진 형식은 올릴 수 없어요. JPG · PNG · WEBP 사진을 골라 주세요.");
    prepareImage.mockRejectedValueOnce(failure);
    const fetchMock = stub();

    const result = uploadAdminPlaceImage(file, "a", { current: null }, vi.fn());
    await expect(result).rejects.toBe(failure);
    expect(fetchMock).not.toHaveBeenCalled();
    expect(adminPlaceWriteErrorMessage("create", "presign", failure))
      .toBe("이 사진 형식은 올릴 수 없어요. JPG · PNG · WEBP 사진을 골라 주세요. 장소는 등록하지 않았어요.");
  });
});
