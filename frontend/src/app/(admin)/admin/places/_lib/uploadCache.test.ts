import { describe, expect, it } from "vitest";
import { findAdminPlaceUpload } from "./uploadCache";

const file = { name: "a.jpg", size: 12, lastModified: 10 };

describe("관리자 장소 사진 업로드 재사용", () => {
  it("같은 파일은 기존 주소를 다시 쓰고 다른 파일은 다시 올립니다", () => {
    const selected = new File(["photo"], file.name, { lastModified: file.lastModified });
    const sameMetadata = new File(["other"], file.name, { lastModified: file.lastModified });
    const entry = { file: selected, subject: "admin:first", mediaId: "1" };
    const cache = { current: entry };
    expect(findAdminPlaceUpload(cache, selected, "admin:first")).toBe(entry);
    expect(findAdminPlaceUpload({ current: null }, selected, "admin:first")).toBeNull();
    expect(findAdminPlaceUpload(cache, sameMetadata, "admin:first")).toBeNull();
    expect(findAdminPlaceUpload(cache, selected, "admin:other")).toBeNull();
  });
});
