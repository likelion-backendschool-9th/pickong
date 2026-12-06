import { describe, expect, it } from "vitest";
import { firstNoteText, firstPhotoUrl, itemCountLabel, placeOfItem, type Post } from "./model";

const place = (id: string) =>
  ({ id, name: id, location: { lat: 0, lng: 0 } }) as unknown as Post["places"][number];

describe("itemCountLabel (#324 리뷰)", () => {
  const withKinds = (kinds: ("photo" | "note")[]) =>
    ({ items: kinds.map((type) => (type === "photo" ? { type, url: "u", placeId: null, caption: null } : { type, placeId: null, text: "t" })) }) as unknown as Post;

  it("사진 · 텍스트 수, 없는 쪽은 빼고 둘 다 없으면 '글만'", () => {
    expect(itemCountLabel(withKinds(["photo", "note", "photo"]))).toBe("사진 2 · 텍스트 1");
    expect(itemCountLabel(withKinds(["note", "note"]))).toBe("텍스트 2");
    expect(itemCountLabel(withKinds(["photo"]))).toBe("사진 1");
    expect(itemCountLabel(withKinds([]))).toBe("글만");
  });
});

describe("항목 (#324)", () => {
  const withItems = {
    items: [
      { type: "note", placeId: "momo", text: "웨이팅 2시간" },
      { type: "photo", url: "a.jpg", placeId: null, caption: "라떼" },
      { type: "photo", url: "b.jpg", placeId: "onyu", caption: null },
    ],
    places: [place("onyu"), place("momo")],
  } as unknown as Post;

  it("placeOfItem: 지금 장면(사진 · 텍스트)의 장소, 없으면 null", () => {
    expect(placeOfItem(withItems, 0)?.id).toBe("momo");
    expect(placeOfItem(withItems, 1)).toBeNull();
    expect(placeOfItem(withItems, 2)?.id).toBe("onyu");
    expect(placeOfItem(withItems, 9)).toBeNull();
  });

  it("firstPhotoUrl · firstNoteText: 텍스트가 앞에 있어도 첫 사진 · 첫 텍스트를 찾음", () => {
    expect(firstPhotoUrl(withItems)).toBe("a.jpg");
    expect(firstNoteText(withItems)).toBe("웨이팅 2시간");
    const textOnly = { items: [{ type: "note", placeId: null, text: "글만" }] } as unknown as Post;
    expect(firstPhotoUrl(textOnly)).toBeNull();
    expect(firstNoteText({ items: [] } as unknown as Post)).toBeNull();
  });
});
