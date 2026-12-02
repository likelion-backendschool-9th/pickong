import { describe, expect, it } from "vitest";
import type { SavedPlacePhoto } from "@/entities/place";
import { changeSavedPlacePhoto, type PhotoChangeDeps } from "./photoChange";

const existing: SavedPlacePhoto = { id: "45", url: "https://signed/old.webp", createdAt: "2026-12-01T00:00:00Z" };
const created: SavedPlacePhoto = { id: "46", url: "https://signed/new.webp", createdAt: "2026-12-01T01:00:00Z" };
const replaced: SavedPlacePhoto = { id: "45", url: "https://signed/new.webp", createdAt: "2026-12-01T01:00:00Z" };

/** 부른 순서를 기록하는 가짜. fail에 단계 이름을 주면 그 단계에서 실패합니다. */
function fakeDeps(fail?: "prepare" | "upload" | "add" | "replace") {
  const calls: string[] = [];
  const step = <T>(name: NonNullable<typeof fail>, label: string, value: T) => async () => {
    calls.push(label);
    if (fail === name) throw new Error(`${name} 실패`);
    return value;
  };
  const deps: PhotoChangeDeps = {
    prepare: (file) => step("prepare", "prepare", file)(),
    upload: () => step("upload", "upload", 100)(),
    addPhoto: (savedPlaceId, mediaId) => step("add", `add:${savedPlaceId}:${mediaId}`, created)(),
    replacePhoto: (savedPlaceId, photoId, mediaId) => step("replace", `replace:${savedPlaceId}:${photoId}:${mediaId}`, replaced)(),
  };
  return { deps, calls };
}

const file = new Blob(["x"], { type: "image/webp" });

describe("changeSavedPlacePhoto", () => {
  it("사진이 없으면 업로드 뒤 등록한다", async () => {
    const { deps, calls } = fakeDeps();

    await expect(changeSavedPlacePhoto({ id: "12", photo: null }, file, deps)).resolves.toEqual(created);
    expect(calls).toEqual(["prepare", "upload", "add:12:100"]);
  });

  it("사진이 있으면 업로드 뒤 바꾸기 한 번만 부른다 (삭제 → 등록으로 나누지 않음)", async () => {
    const { deps, calls } = fakeDeps();

    await expect(changeSavedPlacePhoto({ id: "12", photo: existing }, file, deps)).resolves.toEqual(replaced);
    expect(calls).toEqual(["prepare", "upload", "replace:12:45:100"]);
  });

  it("압축 · 업로드가 실패하면 서버의 사진을 건드리지 않는다", async () => {
    for (const fail of ["prepare", "upload"] as const) {
      const { deps, calls } = fakeDeps(fail);

      await expect(changeSavedPlacePhoto({ id: "12", photo: existing }, file, deps)).rejects.toThrow(`${fail} 실패`);
      expect(calls.some((c) => c.startsWith("replace") || c.startsWith("add"))).toBe(false);
    }
  });

  it("바꾸기가 실패하면 오류를 그대로 넘긴다 (기존 사진은 서버가 지키므로 다시 등록하지 않음)", async () => {
    const { deps, calls } = fakeDeps("replace");

    await expect(changeSavedPlacePhoto({ id: "12", photo: existing }, file, deps)).rejects.toThrow("replace 실패");
    expect(calls).toEqual(["prepare", "upload", "replace:12:45:100"]);
  });
});
