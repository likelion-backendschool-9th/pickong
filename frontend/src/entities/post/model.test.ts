import { describe, expect, it } from "vitest";
import { firstNoteText, firstPhotoUrl, placeOfItem, placeOfPhoto, type Post } from "./model";

const place = (id: string) =>
  ({ id, name: id, location: { lat: 0, lng: 0 } }) as unknown as Post["places"][number];

const post = {
  photos: [
    { url: "1", placeId: "onyu" },
    { url: "2", placeId: "momo" },
    { url: "3", placeId: "momo" },
    { url: "4", placeId: null },
  ],
  places: [place("onyu"), place("momo")],
} as unknown as Post;

describe("placeOfPhoto", () => {
  it("사진을 넘기면 그 사진에 연결된 장소를 돌려준다", () => {
    expect(placeOfPhoto(post, 0)?.id).toBe("onyu");
    expect(placeOfPhoto(post, 2)?.id).toBe("momo");
  });
  it("장소가 없는 사진은 null", () => {
    expect(placeOfPhoto(post, 3)).toBeNull();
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
