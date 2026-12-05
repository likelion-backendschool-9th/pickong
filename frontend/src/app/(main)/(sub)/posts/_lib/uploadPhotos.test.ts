import { describe, expect, it, vi } from "vitest";
import { uploadPhotosInOrder } from "./uploadPhotos";

const photos = [{ key: "a" }, { key: "b" }, { key: "c" }];

describe("uploadPhotosInOrder", () => {
  it("사진 순서대로 올리고 mediaId를 같은 순서로 돌려준다", async () => {
    const ids: Record<string, number> = { a: 11, b: 12, c: 13 };
    const progress: [number, number][] = [];

    const result = await uploadPhotosInOrder(photos, new Map(), async (p) => ids[p.key], (d, t) => progress.push([d, t]));

    expect(result).toEqual([11, 12, 13]);
    expect(progress).toEqual([[0, 3], [1, 3], [2, 3], [3, 3]]);
  });

  it("중간에 실패하면 오류를 던지고, 다시 시도할 때 이미 올린 사진은 다시 올리지 않는다", async () => {
    const uploaded = new Map<string, number>();
    const failOnB = vi.fn(async (p: { key: string }) => {
      if (p.key === "b") throw new Error("네트워크 오류");
      return p.key === "a" ? 1 : 3;
    });

    await expect(uploadPhotosInOrder(photos, uploaded, failOnB, () => {})).rejects.toThrow("네트워크 오류");
    expect(uploaded).toEqual(new Map([["a", 1]]));

    const retry = vi.fn(async (p: { key: string }) => ({ b: 2, c: 3 })[p.key as "b" | "c"]);
    const result = await uploadPhotosInOrder(photos, uploaded, retry, () => {});

    expect(result).toEqual([1, 2, 3]);
    expect(retry.mock.calls.map(([p]) => p.key)).toEqual(["b", "c"]);
  });

  it("순서를 바꾸고 다시 시도해도 바뀐 순서로 돌려준다", async () => {
    const uploaded = new Map([["a", 1], ["b", 2], ["c", 3]]);
    const upload = vi.fn();

    const result = await uploadPhotosInOrder([{ key: "c" }, { key: "a" }, { key: "b" }], uploaded, upload, () => {});

    expect(result).toEqual([3, 1, 2]);
    expect(upload).not.toHaveBeenCalled();
  });
});
