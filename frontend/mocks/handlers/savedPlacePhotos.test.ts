import { createServer, type Server } from "node:http";
import type { AddressInfo } from "node:net";
import { afterAll, beforeAll, beforeEach, describe, expect, it } from "vitest";
import { db, ME_ID } from "../db.ts";
import { createRouter } from "../router.ts";
import { mediaRoutes } from "./media.ts";
import { placeRoutes } from "./places.ts";

/**
 * 저장 장소 사진 mock (#292 · #293 · #301)이 백엔드와 같은 계약 · 오류 코드인지 확인합니다.
 * 사진은 실제 화면처럼 발급(presigned) → mock 저장소 PUT → 확인(confirm)을 거쳐 올립니다.
 */
describe("저장 장소 사진 mock", () => {
  let server: Server;
  let base: string;
  let mySaved: string[];

  beforeAll(async () => {
    const router = createRouter([...mediaRoutes, ...placeRoutes]);
    server = createServer((req, res) => router(req, res));
    await new Promise<void>((resolve) => server.listen(0, "127.0.0.1", () => resolve()));
    base = `http://127.0.0.1:${(server.address() as AddressInfo).port}`;
  });

  afterAll(async () => {
    await new Promise<void>((resolve, reject) => server.close((error) => (error ? reject(error) : resolve())));
  });

  beforeEach(() => {
    for (const s of db.savedPlaces) s.photo = null;
    mySaved = db.savedPlaces.filter((s) => s.ownerId === ME_ID).map((s) => s.id);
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

  /** 발급 → 저장소 PUT → 확인까지 마친 사진 id */
  const upload = async (purpose: "SAVED_PLACE" | "FEED" = "SAVED_PLACE") => {
    const bytes = Buffer.from([0x52, 0x49, 0x46, 0x46, 1, 2, 3, 4]);
    const ticket = await call("POST", "/api/v1/media/presigned", { contentType: "image/webp", sizeBytes: bytes.length, purpose });
    expect(ticket.status).toBe(201);
    const put = await fetch(`${base}${ticket.json.uploadUrl}`, { method: "PUT", headers: { "Content-Type": "image/webp" }, body: bytes });
    expect(put.status).toBe(200);
    const confirmed = await call("POST", `/api/v1/media/${ticket.json.mediaId}/confirm`);
    expect(confirmed.status).toBe(200);
    return { mediaId: ticket.json.mediaId as number, uploadUrl: ticket.json.uploadUrl as string };
  };

  const savedPhoto = async (savedPlaceId: string) =>
    (await call("GET", "/api/v1/saved-places")).json.find((s: { id: string }) => s.id === savedPlaceId).photo;

  it("SAVED_PLACE 사진을 붙이면 201 { id, url, createdAt }, 저장 장소 응답의 photo에 나온다", async () => {
    const { mediaId, uploadUrl } = await upload();

    const added = await call("POST", `/api/v1/saved-places/${mySaved[0]}/photos`, { mediaId });

    expect(added.status).toBe(201);
    expect(added.json).toEqual({ id: expect.any(String), url: uploadUrl, createdAt: expect.any(String) });
    expect(uploadUrl).toContain("saved-places-");
    expect(await savedPhoto(mySaved[0])).toEqual(added.json);
  });

  it("이미 1장 있으면 409 SAVED_PLACE_PHOTO_LIMIT", async () => {
    await call("POST", `/api/v1/saved-places/${mySaved[0]}/photos`, { mediaId: (await upload()).mediaId });

    const second = await call("POST", `/api/v1/saved-places/${mySaved[0]}/photos`, { mediaId: (await upload()).mediaId });

    expect(second.status).toBe(409);
    expect(second.json.code).toBe("SAVED_PLACE_PHOTO_LIMIT");
  });

  it("다른 저장 장소에 붙은 사진 409 PHOTO_ALREADY_ATTACHED, 게시물 사진 400 MEDIA_PURPOSE_MISMATCH", async () => {
    const { mediaId } = await upload();
    await call("POST", `/api/v1/saved-places/${mySaved[0]}/photos`, { mediaId });

    const attached = await call("POST", `/api/v1/saved-places/${mySaved[1]}/photos`, { mediaId });
    const feed = await call("POST", `/api/v1/saved-places/${mySaved[1]}/photos`, { mediaId: (await upload("FEED")).mediaId });

    expect([attached.status, attached.json.code]).toEqual([409, "PHOTO_ALREADY_ATTACHED"]);
    expect([feed.status, feed.json.code]).toEqual([400, "MEDIA_PURPOSE_MISMATCH"]);
  });

  it("없는 저장 장소 404 SAVED_PLACE_NOT_FOUND, mediaId가 없으면 400 INVALID_INPUT, 없는 사진 404 MEDIA_NOT_FOUND", async () => {
    const { mediaId } = await upload();

    const noSaved = await call("POST", "/api/v1/saved-places/sp-none/photos", { mediaId });
    const noMediaId = await call("POST", `/api/v1/saved-places/${mySaved[0]}/photos`, {});
    const noMedia = await call("POST", `/api/v1/saved-places/${mySaved[0]}/photos`, { mediaId: 999_999 });

    expect([noSaved.status, noSaved.json.code]).toEqual([404, "SAVED_PLACE_NOT_FOUND"]);
    expect([noMediaId.status, noMediaId.json.code]).toEqual([400, "INVALID_INPUT"]);
    expect([noMedia.status, noMedia.json.code]).toEqual([404, "MEDIA_NOT_FOUND"]);
  });

  it("삭제: 204, photo가 null이 되고 저장소 파일도 지워져 다시 올릴 수 있다", async () => {
    const { mediaId, uploadUrl } = await upload();
    const added = await call("POST", `/api/v1/saved-places/${mySaved[0]}/photos`, { mediaId });

    const removed = await call("DELETE", `/api/v1/saved-places/${mySaved[0]}/photos/${added.json.id}`);

    expect(removed.status).toBe(204);
    expect(await savedPhoto(mySaved[0])).toBeNull();
    expect((await fetch(`${base}${uploadUrl}`)).status).toBe(404);
    const again = await call("POST", `/api/v1/saved-places/${mySaved[0]}/photos`, { mediaId: (await upload()).mediaId });
    expect(again.status).toBe(201);
  });

  it("삭제: 다른 사진 id · 없는 저장 장소는 404", async () => {
    const added = await call("POST", `/api/v1/saved-places/${mySaved[0]}/photos`, { mediaId: (await upload()).mediaId });

    const wrongPhoto = await call("DELETE", `/api/v1/saved-places/${mySaved[0]}/photos/sph-none`);
    const otherPlace = await call("DELETE", `/api/v1/saved-places/${mySaved[1]}/photos/${added.json.id}`);
    const noSaved = await call("DELETE", `/api/v1/saved-places/sp-none/photos/${added.json.id}`);

    expect([wrongPhoto.status, wrongPhoto.json.code]).toEqual([404, "SAVED_PLACE_PHOTO_NOT_FOUND"]);
    expect([otherPlace.status, otherPlace.json.code]).toEqual([404, "SAVED_PLACE_PHOTO_NOT_FOUND"]);
    expect([noSaved.status, noSaved.json.code]).toEqual([404, "SAVED_PLACE_NOT_FOUND"]);
  });

  it("바꾸기: 200, 같은 사진 id에 새 주소, 기존 저장소 파일은 지워진다", async () => {
    const first = await upload();
    const added = await call("POST", `/api/v1/saved-places/${mySaved[0]}/photos`, { mediaId: first.mediaId });
    const second = await upload();

    const replaced = await call("PUT", `/api/v1/saved-places/${mySaved[0]}/photos/${added.json.id}`, { mediaId: second.mediaId });

    expect(replaced.status).toBe(200);
    expect(replaced.json).toEqual({ id: added.json.id, url: second.uploadUrl, createdAt: expect.any(String) });
    expect(await savedPhoto(mySaved[0])).toEqual(replaced.json);
    expect((await fetch(`${base}${first.uploadUrl}`)).status).toBe(404);
  });

  it("바꾸기: 새 사진이 잘못되면 실패하고 기존 사진은 그대로 남는다", async () => {
    const first = await upload();
    const added = await call("POST", `/api/v1/saved-places/${mySaved[0]}/photos`, { mediaId: first.mediaId });
    const path = `/api/v1/saved-places/${mySaved[0]}/photos/${added.json.id}`;

    const feed = await call("PUT", path, { mediaId: (await upload("FEED")).mediaId });
    const same = await call("PUT", path, { mediaId: first.mediaId });
    const noMedia = await call("PUT", path, { mediaId: 999_999 });
    const noBody = await call("PUT", path, {});

    expect([feed.status, feed.json.code]).toEqual([400, "MEDIA_PURPOSE_MISMATCH"]);
    expect([same.status, same.json.code]).toEqual([409, "PHOTO_ALREADY_ATTACHED"]);
    expect([noMedia.status, noMedia.json.code]).toEqual([404, "MEDIA_NOT_FOUND"]);
    expect([noBody.status, noBody.json.code]).toEqual([400, "INVALID_INPUT"]);
    expect(await savedPhoto(mySaved[0])).toEqual(added.json);
    expect((await fetch(`${base}${first.uploadUrl}`)).status).toBe(200);
  });

  it("바꾸기: 다른 사진 id · 없는 저장 장소는 404", async () => {
    const added = await call("POST", `/api/v1/saved-places/${mySaved[0]}/photos`, { mediaId: (await upload()).mediaId });
    const { mediaId } = await upload();

    const wrongPhoto = await call("PUT", `/api/v1/saved-places/${mySaved[0]}/photos/sph-none`, { mediaId });
    const noSaved = await call("PUT", `/api/v1/saved-places/sp-none/photos/${added.json.id}`, { mediaId });

    expect([wrongPhoto.status, wrongPhoto.json.code]).toEqual([404, "SAVED_PLACE_PHOTO_NOT_FOUND"]);
    expect([noSaved.status, noSaved.json.code]).toEqual([404, "SAVED_PLACE_NOT_FOUND"]);
  });
});
