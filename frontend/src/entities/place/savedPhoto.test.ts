import { describe, expect, it } from "vitest";
import type { Place, SavedPlacePhoto } from "./model";
import { displayPhoto, placeWithDisplayPhoto } from "./savedPhoto";

const place = (imageUrl: string | null): Place => ({
  id: "p-1",
  name: "장소",
  address: "",
  region: "",
  location: { lat: 37.5, lng: 127 },
  category: "CAFE",
  isCustom: false,
  visibility: "PUBLIC",
  description: "",
  imageUrl,
  businessHours: null,
});

const mine: SavedPlacePhoto = { id: "45", url: "https://signed/mine.webp", createdAt: "2026-12-01T00:00:00Z" };

describe("displayPhoto", () => {
  it("내 사진이 있으면 기본 사진보다 내 사진을 보여 준다", () => {
    expect(displayPhoto({ photo: mine, place: place("https://default.jpg") })).toEqual({ url: mine.url, source: "mine" });
  });

  it("내 사진이 없으면 장소 기본 사진", () => {
    expect(displayPhoto({ photo: null, place: place("https://default.jpg") })).toEqual({ url: "https://default.jpg", source: "default" });
  });

  it("둘 다 없으면 null", () => {
    expect(displayPhoto({ photo: null, place: place(null) })).toBeNull();
  });
});

describe("placeWithDisplayPhoto", () => {
  it("사진 자리만 보여 줄 사진으로 바꾸고 나머지 장소 정보와 원본은 그대로 둔다", () => {
    const original = place("https://default.jpg");

    const shown = placeWithDisplayPhoto({ photo: mine, place: original });

    expect(shown).toEqual({ ...original, imageUrl: mine.url });
    expect(original.imageUrl).toBe("https://default.jpg");
    expect(placeWithDisplayPhoto({ photo: null, place: place(null) }).imageUrl).toBeNull();
  });
});
