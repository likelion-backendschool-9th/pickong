import { describe, expect, it } from "vitest";
import type { User } from "@/entities/user";
import { changeProfileImage, type ProfileImageDeps } from "./profileImage";

const updated = { username: "seoyeon", profileImageUrl: "https://pub.example/profiles/a.webp" } as User;

/** 부른 순서를 기록하는 가짜. fail에 단계 이름을 주면 그 단계에서 실패합니다. */
function fakeDeps(fail?: "prepare" | "upload" | "attach") {
  const calls: string[] = [];
  const step = <T>(name: NonNullable<typeof fail>, label: string, value: T) => {
    calls.push(label);
    return fail === name ? Promise.reject(new Error(`${name} 실패`)) : Promise.resolve(value);
  };
  const deps: ProfileImageDeps = {
    prepare: (file) => step("prepare", "prepare", file),
    upload: () => step("upload", "upload", 100),
    attach: (mediaId) => step("attach", `attach:${mediaId}`, updated),
  };
  return { deps, calls };
}

const file = new Blob(["x"], { type: "image/jpeg" });

describe("changeProfileImage", () => {
  it("압축 → 업로드 → 올린 사진 id로 붙이기 순서로 부르고 바뀐 내 정보를 돌려준다", async () => {
    const { deps, calls } = fakeDeps();

    await expect(changeProfileImage(file, deps)).resolves.toBe(updated);
    expect(calls).toEqual(["prepare", "upload", "attach:100"]);
  });

  it("압축 · 업로드가 실패하면 프로필에 붙이지 않는다 (기존 사진 유지)", async () => {
    for (const fail of ["prepare", "upload"] as const) {
      const { deps, calls } = fakeDeps(fail);

      await expect(changeProfileImage(file, deps)).rejects.toThrow(`${fail} 실패`);
      expect(calls.some((c) => c.startsWith("attach"))).toBe(false);
    }
  });
});
