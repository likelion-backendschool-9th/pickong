import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { adminPlaceApi } from "./adminPlaceApi";
import { uploadAdminPlaceImage } from "./adminPlaceUpload";
import { isAdminPlaceMediaId } from "../_lib/models";
import type { AdminPlaceUploadCache } from "../_lib/uploadCache";

// 브라우저 canvas가 없는 테스트 환경: 압축(prepareImage)은 기본으로 원본을 그대로 돌려줌. 압축본을 쓰는지는 아래 테스트에서 따로 확인
const prepareImage = vi.hoisted(() => vi.fn(async (file: Blob) => file));
vi.mock("@/shared/lib/image", async (importOriginal) => ({
  ...(await importOriginal<typeof import("@/shared/lib/image")>()),
  prepareImage,
}));

const photo = new File([new Uint8Array([1, 2, 3])], "photo.png", { type: "image/png" });
const mediaId = "9007199254740993";
const token = "a".repeat(43);
const relativePath = `/api/v1/admin/media/${mediaId}/upload`;
const host = "project-ref.storage.supabase.co";
const endpoint = `https://${host}/storage/v1/s3`;
const query = new URLSearchParams({
  "X-Amz-Algorithm": "AWS4-HMAC-SHA256",
  "X-Amz-Credential": "fixture/20261130/ap-northeast-2/s3/aws4_request",
  "X-Amz-Date": "20261130T000000Z",
  "X-Amz-Expires": "300",
  "X-Amz-SignedHeaders": "content-length;content-type;host;if-none-match",
  "X-Amz-Signature": "0".repeat(64),
});
const signedUrl = `${endpoint}/bucket/admin-places/10000000-0000-4000-8000-000000000000.png?${query}`;
const ticket = { mediaId, uploadUrl: signedUrl, uploadHeaders: { "Content-Type": "image/png", "If-None-Match": "*" } };
const image = { mediaId, url: "/images/photos/cafe.jpg", contentType: photo.type, sizeBytes: photo.size };
const subject = "admin:session-a";
const presign = "/api/v1/admin/media/presigned";
const confirm = `/api/v1/admin/media/${mediaId}/confirm`;
const ok = (value: unknown, status = 200) => Response.json(value, { status });

function transport(...responses: (() => Response)[]) {
  const fetchMock = vi.fn<(path: string, init?: RequestInit) => Promise<Response>>().mockImplementation(async () => {
    const next = responses.shift();
    if (!next) throw new Error("Unexpected request");
    return next();
  });
  vi.stubGlobal("fetch", fetchMock);
  return fetchMock;
}

const upload = (cache: AdminPlaceUploadCache = { current: null }, session = subject) =>
  uploadAdminPlaceImage(photo, session, cache, vi.fn());

beforeEach(() => vi.stubEnv("NEXT_PUBLIC_ADMIN_MEDIA_UPLOAD_ENDPOINT", endpoint));
afterEach(() => {
  vi.unstubAllGlobals();
  vi.unstubAllEnvs();
});

it("Long 문자열의 표현을 엄격히 검사하고 큰 ID를 확인 경로와 장소 요청에 그대로 보낸다", async () => {
  for (const id of ["1", "9007199254740991", "9007199254740992", mediaId, "9223372036854775807"]) {
    expect(isAdminPlaceMediaId(id)).toBe(true);
  }
  for (const id of ["0", "-1", "+1", "01", "1.0", "1e3", "", " 1", "1\n", "9223372036854775808",
    "mock-10000000-0000-4000-8000-000000000000", 1, null, [], {}]) {
    expect(isAdminPlaceMediaId(id)).toBe(false);
  }
  const fetchMock = transport(() => ok(ticket, 201), () => ok(null), () => ok(image), () => ok({ id: "place" }));
  const result = await upload();
  await adminPlaceApi.update("place", { photo: { action: "set", mediaId: result.mediaId } });
  expect(fetchMock.mock.calls[2][0]).toBe(confirm);
  expect(fetchMock.mock.calls[3][1]?.body).toBe(JSON.stringify({ mediaId }));
});

it("비문자열 발급 ID와 일치하지 않는 confirm 응답을 거부한다", async () => {
  for (const id of [null, 9007199254740992, [], {}, "9223372036854775808"]) {
    const fetchMock = transport(() => ok({ ...ticket, mediaId: id }, 201));
    await expect(upload()).rejects.toMatchObject({ code: "MEDIA_INVALID_RESPONSE" });
    expect(fetchMock).toHaveBeenCalledTimes(1);
  }
  for (const payload of [{ ...image, mediaId: "9007199254740992" }, { ...image, mediaId: 9007199254740992 },
    { ...image, sizeBytes: photo.size + 1 }, { ...image, contentType: "image/webp" }, { ...image, url: "" }]) {
    const fetchMock = transport(() => ok(ticket, 201), () => ok(null), () => ok(payload));
    await expect(upload()).rejects.toMatchObject({ code: "MEDIA_INVALID_RESPONSE" });
    expect(fetchMock).toHaveBeenCalledTimes(3);
  }
});

it("동일 출처 경로와 외부 서명 URL의 잘못된 형식을 PUT 전에 거부한다", async () => {
  for (const url of [
    signedUrl.replace("https:", "http:"), signedUrl.replace("https:", ""), signedUrl.replace(host, `user@${host}`),
    signedUrl.replace(host, `${host}.example.invalid`), signedUrl.replace(host, `${host}:8443`),
    signedUrl + "#fragment", signedUrl.replace("/admin-places/", "/other/"), signedUrl.replace("/bucket/", "/x/../bucket/"),
    signedUrl.replace("X-Amz-Signature=", "signature="),
    signedUrl.replace("%2Fap-northeast-2%2F", "%2FAP_NE%2F"), signedUrl.replace("X-Amz-Expires=300", "X-Amz-Expires=0"),
    signedUrl.replace("/storage/v1/s3/", "/"),
    signedUrl.replace("content-length%3B", ""), relativePath, relativePath + "?token=",
    relativePath + `?token=${token}&extra=1`, relativePath + `?token=${token}&token=${token}`,
    relativePath.replace(mediaId, "1") + `?token=${token}`, relativePath.replace("/upload", "/%75pload") + `?token=${token}`,
  ]) {
    const fetchMock = transport(() => ok({ ...ticket, uploadUrl: url }, 201));
    await expect(upload()).rejects.toMatchObject({ code: "MEDIA_INVALID_RESPONSE" });
    expect(fetchMock.mock.calls.map(([path]) => path)).toEqual([presign]);
  }
});

it("S3 서명 주소와 동일 출처 주소 원문, 파일 객체, 두 헤더만 PUT에 전달한다", async () => {
  for (const uploadUrl of [signedUrl, relativePath + `?token=${token}`]) {
    const fetchMock = transport(() => ok({ ...ticket, uploadUrl }, 201), () => ok(null), () => ok(image));
    await expect(upload()).resolves.toEqual(image);
    const [path, options] = fetchMock.mock.calls[1];
    expect(path === uploadUrl).toBe(true);
    expect(options).toMatchObject({ method: "PUT", credentials: "omit", redirect: "error" });
    expect(options?.body).toBe(photo);
    expect(Object.fromEntries(new Headers(options?.headers))).toEqual({ "content-type": "image/png", "if-none-match": "*" });
  }
});

it("필수 헤더 누락, MIME·조건 불일치, 추가·중복 헤더는 전송하지 않는다", async () => {
  for (const uploadHeaders of [
    { "If-None-Match": "*" }, { "Content-Type": "image/png" },
    { ...ticket.uploadHeaders, "Content-Type": "image/webp" },
    { ...ticket.uploadHeaders, "If-None-Match": "wrong" },
    { ...ticket.uploadHeaders, "Content-Length": "3" },
    { ...ticket.uploadHeaders, "content-type": "image/png" },
  ]) {
    const fetchMock = transport(() => ok({ ...ticket, uploadHeaders }, 201));
    await expect(upload()).rejects.toMatchObject({ code: "MEDIA_INVALID_RESPONSE" });
    expect(fetchMock.mock.calls.map(([path]) => path)).toEqual([presign]);
  }
});

it("PUT 5xx 이후 미저장이면 새 티켓으로 재시도하고, 토큰 거부는 즉시 실패한다", async () => {
  const cache: AdminPlaceUploadCache = { current: null };
  const fetchMock = transport(
    () => ok(ticket, 201), () => ok(null, 503), () => ok({ code: "MEDIA_NOT_UPLOADED" }, 400),
    () => ok(ticket, 201), () => ok(null, 403),
  );
  await expect(upload(cache)).rejects.toMatchObject({ code: "MEDIA_PUT_FAILED", status: 503 });
  expect(cache.current).toBeNull();
  await expect(upload(cache)).rejects.toMatchObject({ code: "MEDIA_PUT_FAILED", status: 403 });
  expect(cache.current).toBeNull();
  expect(fetchMock.mock.calls.map(([, init]) => init?.method)).toEqual(["POST", "PUT", "POST", "POST", "PUT"]);
  expect(fetchMock.mock.calls[2][0]).toBe(confirm);
});

it("영구 confirm 오류의 티켓을 버리고 새 로그인 세션에서 확정 결과를 재사용하지 않는다", async () => {
  for (const [code, status] of [["MEDIA_FILE_MISMATCH", 400], ["MEDIA_UPLOAD_FAILED", 409], ["MEDIA_NOT_FOUND", 404]] as const) {
    const cache: AdminPlaceUploadCache = { current: { file: photo, subject, mediaId } };
    const fetchMock = transport(() => ok({ code }, status));
    await expect(upload(cache)).rejects.toMatchObject({ code });
    expect(fetchMock.mock.calls.map(([path]) => path)).toEqual([confirm]);
    expect(cache.current).toBeNull();
  }
  const cache: AdminPlaceUploadCache = { current: { file: photo, subject, mediaId, confirmed: image } };
  const fetchMock = transport(() => ok(ticket, 201), () => ok(null), () => ok(image));
  await expect(upload(cache, "admin:fresh-session")).resolves.toEqual(image);
  expect(fetchMock.mock.calls[0][0]).toBe(presign);
  expect(cache.current?.subject).toBe("admin:fresh-session");
});
