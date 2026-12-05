import { describe, expect, it } from "vitest";
import type { FeedPlaceDto, PostDto } from "./dto";
import { toFeedPlace, toPost, toPostItems, previewTextOf } from "./mapper";

/** 백엔드 FeedResponse(PR #209) 그대로의 예시. 백엔드가 더 보내는 필드(sponsored 등)는 무시함 */
const backendPost = {
  id: "12",
  author: { id: "b1c2-public-uuid", username: "jimin", nickname: "지민", profileImageUrl: null, region: null },
  photos: [{ url: "https://project-ref.storage.supabase.co/storage/v1/s3/feed-images/feeds/a.jpg?X-Amz-Signature=x", placeId: "p-uuid" }],
  places: [
    {
      id: "p-uuid",
      name: "카페 온유",
      address: null,
      region: "서울 성동구",
      lat: 37.54,
      lng: 127.05,
      category: "CAFE",
      isCustom: false,
      visibility: "PUBLIC",
      description: null,
      imageUrl: null,
      businessHours: null,
    },
  ],
  content: "본문",
  visibility: "PUBLIC",
  likeCount: 3,
  commentCount: 1,
  isLiked: true,
  isBookmarked: false,
  sponsored: false,
  sponsorName: null,
  createdAt: "2026-11-29T08:00:00Z",
  updatedAt: "2026-11-29T08:00:00Z",
} as unknown as PostDto;

describe("toPost (백엔드 FeedResponse)", () => {
  it("작성자 요약을 그대로 옮기고, 없는 지역은 빈 문자열로 둔다", () => {
    const post = toPost(backendPost);

    expect(post.author).toEqual({ id: "b1c2-public-uuid", username: "jimin", nickname: "지민", profileImageUrl: null, region: "" });
  });

  it("사진 주소 · 사진별 장소 · 장소 정보와 보는 사람 기준 좋아요 · 북마크를 옮긴다", () => {
    const post = toPost(backendPost);

    expect(post.id).toBe("12");
    expect(post.photos).toEqual([{ url: "https://project-ref.storage.supabase.co/storage/v1/s3/feed-images/feeds/a.jpg?X-Amz-Signature=x", placeId: "p-uuid" }]);
    expect(post.places[0]).toMatchObject({ id: "p-uuid", name: "카페 온유", address: "", location: { lat: 37.54, lng: 127.05 } });
    expect(post.isLiked).toBe(true);
    expect(post.isBookmarked).toBe(false);
  });
});

describe("toPost 본문", () => {
  it("본문 나누기를 켜고 비워 둔 게시물(content null)은 빈 문자열로 둔다 (#308, 카드가 첫 줄을 잘라 씀)", () => {
    expect(toPost({ ...backendPost, content: null } as Parameters<typeof toPost>[0]).content).toBe("");
  });

  it("미리보기 글: 본문 → 없으면 항목 순서상 첫 한마디 · 텍스트 글 → 둘 다 없으면 빈 문자열", () => {
    const photo = (caption: string | null) => ({ type: "PHOTO" as const, url: "u", placeId: null, caption, text: null });
    const note = (text: string) => ({ type: "NOTE" as const, url: null, placeId: null, caption: null, text });
    expect(previewTextOf("본문", [note("메모")])).toBe("본문");
    expect(previewTextOf(null, [photo(null), note("메모"), photo("한마디")])).toBe("메모");
    expect(previewTextOf(" ", [photo("  "), photo("한마디")])).toBe("한마디");
    expect(previewTextOf(null, undefined)).toBe("");
  });
});

describe("toPostItems (#324)", () => {
  const photo = (url: string | null, caption: string | null) => ({ type: "PHOTO" as const, url, placeId: "p", caption, text: null });
  const note = (text: string) => ({ type: "NOTE" as const, url: null, placeId: null, caption: null, text });

  it("응답 items 순서 그대로 사진 · 텍스트로, 빈 한마디는 null", () => {
    expect(toPostItems({ photos: [], items: [photo("a.jpg", "라떼"), note("메모"), photo("b.jpg", "  ")] })).toEqual([
      { type: "photo", url: "a.jpg", placeId: "p", caption: "라떼", mediaFileId: null },
      { type: "note", placeId: null, text: "메모" },
      { type: "photo", url: "b.jpg", placeId: "p", caption: null, mediaFileId: null },
    ]);
  });

  it("주소가 없는 사진 항목은 뺌 (깨진 이미지 방지)", () => {
    expect(toPostItems({ photos: [], items: [photo(null, "x"), note("메모")] })).toEqual([{ type: "note", placeId: null, text: "메모" }]);
  });

  it("items가 없는 예전 응답이면 photos를 한마디 없는 사진 항목으로", () => {
    expect(toPostItems({ photos: [{ url: "a.jpg", placeId: null }] })).toEqual([{ type: "photo", url: "a.jpg", placeId: null, caption: null, mediaFileId: null }]);
  });
});

describe("toFeedPlace (백엔드 FeedPlaceResponse, PR #211)", () => {
  it("postIds(문자열) · postCount를 옮긴다", () => {
    const dto = {
      place: { ...backendPost.places[0], sourceType: "SYSTEM" },
      postIds: ["12", "15"],
      postCount: 2,
    } as unknown as FeedPlaceDto;

    expect(toFeedPlace(dto)).toMatchObject({ postIds: ["12", "15"], postCount: 2, place: { id: "p-uuid" } });
  });
});
