import { describe, expect, it } from "vitest";
import type { SavedPlacePhoto } from "@/entities/place";
import { changeSavedPlacePhoto, type PhotoChangeDeps } from "./photoChange";

const existing: SavedPlacePhoto = { id: "45", url: "https://signed/old.webp", createdAt: "2026-12-01T00:00:00Z" };
const created: SavedPlacePhoto = { id: "46", url: "https://signed/new.webp", createdAt: "2026-12-01T01:00:00Z" };

/** 부른 순서를 기록하는 가짜. fail에 단계 이름을 주면 그 단계에서 실패합니다. */
function fakeDeps(fail?: "prepare" | "upload" | "remove" | "add") {
  const calls: string[] = [];
  const step = <T>(name: NonNullable<typeof fail>, label: string, value: T) => async () => {
    calls.push(label);
    if (fail === name) throw new Error(`${name} 실패`);
    return value;
  };
  const deps: PhotoChangeDeps = {
    prepare: (file) => step("prepare", "prepare", file)(),
    upload: () => step("upload", "upload", 100)(),
    removePhoto: (savedPlaceId, photoId) => step("remove", `remove:${savedPlaceId}:${photoId}`, undefined)(),
    addPhoto: (savedPlaceId, mediaId) => step("add", `add:${savedPlaceId}:${mediaId}`, created)(),
  };
  return { deps, calls };
}

const file = new Blob(["x"], { type: "image/webp" });

describe("changeSavedPlacePhoto", () => {
  it("사진이 없으면 업로드 뒤 바로 등록한다 (삭제 없음)", async () => {
    const { deps, calls } = fakeDeps();

    await expect(changeSavedPlacePhoto({ id: "12", photo: null }, file, deps)).resolves.toEqual(created);
    expect(calls).toEqual(["prepare", "upload", "add:12:100"]);
  });

  it("사진이 있으면 업로드 → 기존 사진 삭제 → 새 사진 등록 순서 (1장 제한이라 삭제가 먼저)", async () => {
    const { deps, calls } = fakeDeps();

    await changeSavedPlacePhoto({ id: "12", photo: existing }, file, deps);
    expect(calls).toEqual(["prepare", "upload", "remove:12:45", "add:12:100"]);
  });

  it("압축 · 업로드가 실패하면 기존 사진을 지우지 않는다", async () => {
    for (const fail of ["prepare", "upload"] as const) {
      const { deps, calls } = fakeDeps(fail);

      await expect(changeSavedPlacePhoto({ id: "12", photo: existing }, file, deps)).rejects.toThrow(`${fail} 실패`);
      expect(calls.some((c) => c.startsWith("remove"))).toBe(false);
    }
  });

  it("기존 사진 삭제가 실패하면 새 사진을 붙이지 않는다", async () => {
    const { deps, calls } = fakeDeps("remove");

    await expect(changeSavedPlacePhoto({ id: "12", photo: existing }, file, deps)).rejects.toThrow("remove 실패");
    expect(calls.some((c) => c.startsWith("add"))).toBe(false);
  });
});
