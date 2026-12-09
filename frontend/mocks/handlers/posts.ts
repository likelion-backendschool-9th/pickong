import { canView, db, findPlace, findUser, isFollowing, ME_ID, nextId, placeDto, postDto, postPlaceIds, userDto } from "../db.ts";
import { myInterests, placeCategoriesOf } from "../lib/interests.ts";
import { inBounds } from "../lib/placeMap.ts";
import { mixTasteAndExplore } from "../lib/recommendationMix.ts";
import { HttpError, notFound, redirect, type Route } from "../router.ts";
import type { PostRow } from "../fixtures/types.ts";
import { attachablePhotoUrls } from "./media.ts";

const postOr404 = (id: string) => {
  const post = db.posts.find((p) => p.id === id);
  if (!post || !canView(post.authorId, post.visibility)) return notFound("게시물");
  return post;
};

/**
 * 피드에 보이는 게시물 (최신순). 목록과 지도가 같은 기준을 씁니다.
 * - following: 나와 내가 팔로우하는 사람의 게시물 (볼 수 있는 것만)
 * - recommended: 다른 사람의 전체 공개 게시물. 내 장소 취향(관심사 #595)이 있으면 맞는 글(취향)과 나머지(탐색)를 3 : 2로 섞음 (#602)
 * - region: 게시물에 연결된 장소 중 하나라도 해당 지역이면 포함 (없거나 "전국"이면 전체)
 */
const feedPosts = (tab: string, region?: string | null) => {
  const posts = db.posts
    .filter((p) => canView(p.authorId, p.visibility))
    .filter((p) =>
      tab === "recommended"
        ? p.authorId !== ME_ID && p.visibility === "PUBLIC"
        : p.authorId === ME_ID || isFollowing(ME_ID, p.authorId),
    )
    .sort((a, b) => b.createdAt.localeCompare(a.createdAt));

  // 쉼표 구분 다중 지역. 게시물 장소가 선택된 지역 중 하나라도 startsWith이면 포함
  const regions = (region ?? "").split(",").filter(Boolean);
  const inRegion =
    regions.length === 0
      ? posts
      : posts.filter((p) =>
          postPlaceIds(p).some((placeId) => {
            const place = findPlace(placeId);
            return place && regions.some((r) => place.region?.startsWith(r));
          }),
        );
  if (tab !== "recommended") return inRegion;

  // 취향 줄기: 게시물 장소 중 하나라도 내 장소 취향의 카테고리면. 취향을 고른 적 없으면 지금처럼 최신순
  const categories = placeCategoriesOf(myInterests.codes);
  if (categories.length === 0) return inRegion;
  const isTaste = (p: PostRow) =>
    postPlaceIds(p).some((placeId) => categories.includes(String(findPlace(placeId)?.category)));
  return mixTasteAndExplore(inRegion.filter(isTaste), inRegion.filter((p) => !isTaste(p)));
};

/** 백엔드 BoundingBox.isTooLarge와 같은 한도: 가로 · 세로 중 긴 변이 16km를 넘으면 거절 */
const MAX_BOUNDS_METERS = 16_000;
const spanMeters = (south: number, north: number, west: number, east: number) => {
  const toRad = (d: number) => (d * Math.PI) / 180;
  const midLat = toRad((south + north) / 2);
  const height = toRad(north - south) * 6_371_000;
  const width = toRad(east - west) * 6_371_000 * Math.cos(midLat);
  return Math.max(height, width);
};

type MockComment = (typeof db.comments)[number];

/** 살아 있는(삭제되지 않은) 답글 */
const liveReplies = (commentId: string) => db.comments.filter((c) => c.parentId === commentId && !c.deleted);

/** mock 댓글 id("cm-12")의 순번. 백엔드의 숫자 id처럼 만든 순서대로 커짐 */
const seqOf = (comment: MockComment) => Number(comment.id.split("-").pop());

/**
 * 댓글 · 답글 커서 페이지 (#233). 백엔드와 같은 규칙 (#304 리뷰)
 * - 순서: 오래된순 = id 오름차순, 최신순 = id 내림차순 (답글은 항상 오래된순)
 * - cursor: 이전 페이지 마지막 댓글의 id(순번). 다음 페이지는 그보다 뒤(오래된순 id > cursor, 최신순 id < cursor)
 * - limit 필수 1~50, nextCursor는 숫자. 위치가 아니라 id라서 그사이 댓글이 생기거나 지워져도 겹치거나 빠지지 않음
 */
function commentPage(list: MockComment[], query: URLSearchParams, newest = false) {
  const limit = Number(query.get("limit"));
  if (!Number.isInteger(limit) || limit < 1 || limit > 50) throw new HttpError(400, "INVALID_INPUT", "limit은 1 이상 50 이하여야 합니다");
  const cursor = query.get("cursor") ? Number(query.get("cursor")) : null;
  const ordered = [...list].sort((a, b) => (newest ? seqOf(b) - seqOf(a) : seqOf(a) - seqOf(b)));
  const after = cursor == null ? ordered : ordered.filter((c) => (newest ? seqOf(c) < cursor : seqOf(c) > cursor));
  const page = after.slice(0, limit);
  const hasNext = after.length > limit;
  return { comments: page.map(commentDto), nextCursor: hasNext ? seqOf(page[page.length - 1]) : null, hasNext };
}

/** 백엔드 CommentResponse 모양 (작성자 요약, 답글 수, 삭제면 본문 없음, 남의 숨긴 댓글은 본문과 작성자 없음) */
const commentDto = (c: MockComment) => {
  const hidden = !c.deleted && Boolean(c.hidden);
  const masked = hidden && c.authorId !== ME_ID;
  return {
    ...c,
    deleted: c.deleted ?? false,
    hidden,
    content: c.deleted || masked ? null : c.content,
    replyCount: c.parentId ? 0 : liveReplies(c.id).length,
    author: masked ? null : userDto(findUser(c.authorId)!),
  };
};

/** 숨긴 댓글에는 답글, 수정을 받지 않음 (백엔드 COMMENT_HIDDEN) */
function ensureNotHidden(comment: MockComment | undefined) {
  if (comment?.hidden) throw new HttpError(400, "COMMENT_HIDDEN", "숨김 처리된 댓글입니다");
}

/**
 * 게시물 작성 · 수정 요청 확인과 저장할 내용 만들기 (#308 · #327). 백엔드 CreateFeedRequest · UpdateFeedRequest와 같은 규칙
 * existing이 있으면 수정: 이 게시물에 원래 있던 사진은 다시 확인하지 않음
 */
function postContent(body: any, existing?: PostRow) {
    // 백엔드 CreateFeedRequest와 같음 (#308): items[{ type: PHOTO|NOTE, mediaFileId, placeId, caption, text }] + splitContent
    // 예전 mediaFileIds(장소 없음)도 받음. 확인 순서: 본문(400) → 개수 · 텍스트 글 · 한마디(400) → 중복(400) → 장소(404) → 사진 확인(404 · 409 · 400) → 다른 게시물 사용(409)
    type ItemInput = { type?: string; mediaFileId?: unknown; placeId?: string | null; caption?: string | null; text?: string | null };
    // 백엔드처럼 입력 형식은 하나만 (items · photos · mediaFileIds를 함께 보내면 400), 예전 mediaFileIds는 10장까지(@Size, 400 INVALID_INPUT)
    if ([body?.items, body?.photos, body?.mediaFileIds].filter((v) => v != null).length > 1) {
      throw new HttpError(400, "INVALID_INPUT", "items · photos · mediaFileIds는 함께 보낼 수 없어요.");
    }
    if (Array.isArray(body?.mediaFileIds) && body.mediaFileIds.length > 10) {
      throw new HttpError(400, "INVALID_INPUT", "사진은 10장까지 올릴 수 있어요.");
    }
    // 장소 id 형식(백엔드는 UUID가 아니면 @Pattern 400)은 보지 않음: mock 장소 id(p-onyu 등)가 UUID가 아니라서. 없는 장소는 아래에서 404
    const items: ItemInput[] = Array.isArray(body?.items)
      ? body.items
      : Array.isArray(body?.photos)
      ? // 예전 형식 photos[{ mediaFileId, placeId }]도 사진 항목으로 (#214, 백엔드 FeedItemInputs와 같음, #330 리뷰)
        body.photos.map((ph: { mediaFileId?: unknown; placeId?: string | null }) => ({ type: "PHOTO", mediaFileId: ph?.mediaFileId, placeId: ph?.placeId ?? null }))
      : (Array.isArray(body?.mediaFileIds) ? body.mediaFileIds : []).map((id: unknown) => ({ type: "PHOTO", mediaFileId: id }));
    const split = body?.splitContent === true;
    const blank = (v: unknown) => !String(v ?? "").trim();
    if (!split && blank(body?.content)) throw new HttpError(400, "INVALID_INPUT", "내용은 필수입니다.");
    const photoItems = items.filter((it) => it.type === "PHOTO");
    const noteItems = items.filter((it) => it.type === "NOTE");
    if (photoItems.length > 10) throw new HttpError(400, "FEED_PHOTO_LIMIT_EXCEEDED", "사진은 10장까지 올릴 수 있어요.");
    if (noteItems.length > 10) throw new HttpError(400, "FEED_NOTE_LIMIT_EXCEEDED", "텍스트는 10개까지 넣을 수 있어요.");
    if (noteItems.some((it) => blank(it.text))) throw new HttpError(400, "FEED_NOTE_CONTENT_REQUIRED", "텍스트 내용을 써 주세요.");
    if (!split && photoItems.some((it) => !blank(it.caption))) {
      throw new HttpError(400, "FEED_PHOTO_CAPTION_NOT_ALLOWED", "사진마다 한마디 쓰기를 켜야 한마디를 쓸 수 있어요.");
    }
    // 한마디 · 텍스트 500자 (백엔드 Feed.MAX_ITEM_TEXT, 코드 포인트 기준)
    if (items.some((it) => [...String((it.type === "NOTE" ? it.text : it.caption) ?? "")].length > 500)) {
      throw new HttpError(400, "FEED_ITEM_TEXT_TOO_LONG", "한마디와 텍스트는 500자까지 쓸 수 있어요.");
    }
    if (blank(body?.content) && items.every((it) => blank(it.type === "NOTE" ? it.text : it.caption))) {
      throw new HttpError(400, "FEED_TEXT_REQUIRED", "본문이나 한마디, 텍스트 중 하나는 써 주세요.");
    }
    const ids = photoItems.map((it) => it.mediaFileId);
    if (ids.some((id) => typeof id !== "number")) throw new HttpError(400, "INVALID_INPUT", "사진 id가 올바르지 않아요.");
    const mediaFileIds = ids as number[];
    if (new Set(mediaFileIds).size !== mediaFileIds.length) {
      throw new HttpError(400, "FEED_PHOTO_DUPLICATED", "같은 사진을 두 번 올릴 수 없어요.");
    }
    // 장소: 없는 장소면 백엔드처럼 404 (사진 · 텍스트 모두)
    for (const it of items) {
      if (it.placeId && !findPlace(it.placeId)) throw new HttpError(404, "PLACE_NOT_FOUND", "장소를 찾을 수 없습니다");
    }
    // 수정이면 이 게시물에 원래 있던 사진(mediaFileId)은 다시 확인하지 않고 그 주소를 씀 (백엔드 ensurePhotosAttachable의 retained)
    const retained = new Map((existing?.items ?? []).flatMap((it) => (it.type === "PHOTO" && it.mediaFileId != null ? [[it.mediaFileId, it.url] as const] : [])));
    const newIds = mediaFileIds.filter((id) => !retained.has(id));
    const newUrls = attachablePhotoUrls(ME_ID, newIds);
    if (db.posts.some((p) => p.id !== existing?.id && p.photos.some((ph) => newUrls.includes(ph.url)))) {
      throw new HttpError(409, "FEED_PHOTO_IN_USE", "이미 다른 게시물에 올린 사진이에요. 사진을 새로 올려 주세요.");
    }
    const urlOf = new Map([...retained, ...newIds.map((id, i) => [id, newUrls[i]] as const)]);
    const urls = mediaFileIds.map((id) => urlOf.get(id) as string);
    // 항목을 보낸 순서대로 저장 (#324): 사진은 올린 순서의 주소 · 장소 · 한마디(나누기를 켰을 때만), 텍스트는 글 · 장소
    let photoIndex = 0;
    const rowItems = items.map((it) =>
      it.type === "PHOTO"
        ? {
            type: "PHOTO" as const,
            url: urls[photoIndex],
            mediaFileId: mediaFileIds[photoIndex++],
            placeId: it.placeId ?? null,
            caption: split && !blank(it.caption) ? String(it.caption) : null,
          }
        : { type: "NOTE" as const, placeId: it.placeId ?? null, text: String(it.text).trim() },
    );
    return {
      photos: urls.map((url, i) => ({ url, placeId: photoItems[i]?.placeId ?? null })),
      items: rowItems,
      splitContent: split,
      content: String(body?.content ?? ""),
      visibility: body?.visibility ?? "PUBLIC",
    };
}

export const postRoutes: Route[] = [
  {
    method: "GET",
    path: "/api/v1/feeds",
    delay: 300,
    handler: ({ query }) => {
      // limit: 백엔드 필수 파라미터 (1~50). cursor: 이전 페이지의 다음 시작 인덱스 (숫자)
      const limit = Math.min(50, Math.max(1, Number(query.get("limit") ?? "10")));
      const startIdx = query.get("cursor") ? Number(query.get("cursor")) : 0;
      const all = feedPosts(query.get("tab") ?? "following", query.get("region")).map(postDto);
      const feeds = all.slice(startIdx, startIdx + limit);
      const nextIdx = startIdx + limit;
      const hasNext = nextIdx < all.length;
      // nextCursor는 다음 페이지 시작 인덱스. 백엔드처럼 문자열로 보냄(#200). 더 이상 없으면 null
      return { feeds, nextCursor: hasNext ? String(nextIdx) : null, hasNext };
    },
  },
  {
    /** 피드 지도: 피드 탭(팔로잉 · 추천)과 같은 기준의 게시물에 연결된 장소 (내 지도와 별개). postIds는 최신순 */
    method: "GET",
    path: "/api/v1/feeds/places",
    delay: 300,
    handler: ({ query }) => {
      const byPlace = new Map<string, string[]>();
      for (const post of feedPosts(query.get("tab") ?? "following", query.get("region"))) {
        for (const placeId of postPlaceIds(post)) {
          const list = byPlace.get(placeId) ?? [];
          list.push(post.id);
          byPlace.set(placeId, list);
        }
      }
      return [...byPlace.entries()].map(([placeId, postIds]) => ({
        place: placeDto(findPlace(placeId)!),
        postIds,
        postCount: postIds.length,
      }));
    },
  },
  {
    /**
     * 지도 범위 게시물 장소 (#300, 내 지도의 ‘게시물 장소’ 층). 피드 탭과 달리 내가 볼 수 있는 모든 게시물의 장소입니다.
     * 백엔드처럼 bbox 필수(형식이 틀리면 400 INVALID_INPUT), 한 변 16km를 넘으면 400 BOUNDS_TOO_LARGE. postIds는 최신순
     */
    method: "GET",
    path: "/api/v1/feeds/places/in-bounds",
    delay: 200,
    handler: ({ query }) => {
      const [west, south, east, north] = (query.get("bbox") ?? "").split(",").map(Number);
      const valid = [west, south, east, north].every(Number.isFinite) && west <= east && south <= north &&
        west >= -180 && east <= 180 && south >= -90 && north <= 90;
      if (!valid) throw new HttpError(400, "INVALID_INPUT", "지도 범위를 확인해 주세요.");
      if (spanMeters(south, north, west, east) > MAX_BOUNDS_METERS) {
        throw new HttpError(400, "BOUNDS_TOO_LARGE", "지도를 조금 더 확대해 주세요.");
      }
      const bounds = { west, south, east, north };
      const category = query.get("category");
      const byPlace = new Map<string, string[]>();
      const readable = db.posts
        .filter((p) => canView(p.authorId, p.visibility))
        .sort((a, b) => b.createdAt.localeCompare(a.createdAt));
      for (const post of readable) {
        // 사진 · 텍스트 항목의 장소 모두 (백엔드처럼 feed_places 기준)
        for (const placeId of postPlaceIds(post)) {
          const place = findPlace(placeId);
          if (!place || !inBounds(place, bounds) || (category && place.category !== category)) continue;
          const list = byPlace.get(place.id) ?? [];
          list.push(post.id);
          byPlace.set(place.id, list);
        }
      }
      return [...byPlace.entries()].slice(0, 500).map(([placeId, postIds]) => ({
        place: placeDto(findPlace(placeId)!),
        postIds,
        postCount: postIds.length,
      }));
    },
  },
  { method: "GET", path: "/api/v1/feeds/:id", handler: ({ params }) => postDto(postOr404(params.id)) },
  {
    // 게시물 삭제 (#327): 백엔드처럼 볼 수 없거나 없는 글 404 → 남의 글 403 → 하드 삭제(댓글도 같이), 204
    method: "DELETE",
    path: "/api/v1/feeds/:id",
    handler: ({ params }) => {
      const post = postOr404(params.id);
      if (post.authorId !== ME_ID) throw new HttpError(403, "FEED_NOT_OWNER", "본인의 게시물만 삭제할 수 있습니다");
      db.posts = db.posts.filter((p) => p.id !== post.id);
      db.comments = db.comments.filter((c) => c.postId !== post.id);
      return undefined;
    },
  },
  {
    // 게시물 대표 사진: 첫 사진으로 302 (백엔드는 서명된 주소로 보냄). 알림 · 채팅 게시물 카드가 씀
    method: "GET",
    path: "/api/v1/feeds/:id/cover",
    handler: ({ params }) => {
      const url = postDto(postOr404(params.id)).photos[0]?.url;
      return url ? redirect(url) : notFound("사진");
    },
  },
  {
    method: "POST",
    path: "/api/v1/feeds",
    delay: 600,
    handler: ({ body }) => {
      const post = {
        id: nextId("post"),
        authorId: ME_ID,
        ...postContent(body),
        likeCount: 0,
        likedByMe: false,
        bookmarkedByMe: false,
        createdAt: new Date().toISOString(),
      };
      db.posts.unshift(post);
      return postDto(post);
    },
  },
  {
    // 게시물 수정 (#327): 백엔드처럼 없는 · 볼 수 없는 글 404 → 남의 글 403 → 작성과 같은 확인 → 통째로 바꿈
    method: "PUT",
    path: "/api/v1/feeds/:id",
    delay: 400,
    handler: ({ params, body }) => {
      const post = postOr404(params.id);
      if (post.authorId !== ME_ID) throw new HttpError(403, "FEED_NOT_OWNER", "본인의 게시물만 수정할 수 있습니다");
      Object.assign(post, postContent(body, post));
      return postDto(post);
    },
  },
  {
    method: "POST",
    path: "/api/v1/feeds/:id/likes",
    handler: ({ params }) => {
      const post = postOr404(params.id);
      if (!post.likedByMe) {
        post.likedByMe = true;
        post.likeCount += 1;
      }
      return postDto(post);
    },
  },
  {
    method: "DELETE",
    path: "/api/v1/feeds/:id/likes",
    handler: ({ params }) => {
      const post = postOr404(params.id);
      if (post.likedByMe) {
        post.likedByMe = false;
        post.likeCount -= 1;
      }
      return postDto(post);
    },
  },
  {
    /** 내 북마크 목록 (#420). mock은 북마크 시각을 저장하지 않아 게시물 순서대로 줌 */
    method: "GET",
    path: "/api/v1/me/bookmarked-feeds",
    handler: ({ query }) => {
      const limit = Math.min(50, Math.max(1, Number(query.get("limit") ?? "10")));
      const startIdx = query.get("cursor") ? Number(query.get("cursor")) : 0;
      const all = db.posts.filter((p) => p.bookmarkedByMe);
      const nextIdx = startIdx + limit;
      const hasNext = nextIdx < all.length;
      return { feeds: all.slice(startIdx, nextIdx).map(postDto), nextCursor: hasNext ? String(nextIdx) : null, hasNext };
    },
  },
  {
    method: "POST",
    path: "/api/v1/feeds/:id/bookmarks",
    handler: ({ params }) => {
      const post = postOr404(params.id);
      post.bookmarkedByMe = true;
      return postDto(post);
    },
  },
  {
    method: "DELETE",
    path: "/api/v1/feeds/:id/bookmarks",
    handler: ({ params }) => {
      const post = postOr404(params.id);
      post.bookmarkedByMe = false;
      return postDto(post);
    },
  },
  {
    method: "GET",
    path: "/api/v1/feeds/:id/comments",
    // 백엔드와 같음: 최상위 댓글만 커서 페이지로(limit 1~50). 삭제된 댓글은 살아 있는 답글이 있을 때만 남음
    handler: ({ params, query }) => {
      postOr404(params.id);
      // 백엔드 #225와 같음: sort=oldest(기본) | newest, 그 밖은 400
      const sort = query.get("sort") ?? "oldest";
      if (sort !== "oldest" && sort !== "newest") throw new HttpError(400, "INVALID_COMMENT_SORT", "sort는 oldest 또는 newest만 허용됩니다");
      const roots = db.comments
        .filter((c) => c.postId === params.id && !c.parentId)
        .filter((c) => !c.deleted || liveReplies(c.id).length > 0);
      return commentPage(roots, query, sort === "newest");
    },
  },
  {
    method: "GET",
    path: "/api/v1/feeds/:id/comments/:commentId",
    // 댓글 하나 (#319, 알림에서 바로 갈 때). 답글이면 원래 댓글과 함께. 지운 댓글은 답글이 남은 원래 댓글만 보임
    handler: ({ params }) => {
      postOr404(params.id);
      const notFound404 = () => new HttpError(404, "COMMENT_NOT_FOUND", "댓글을 찾을 수 없습니다");
      const target = db.comments.find((c) => c.id === params.commentId && c.postId === params.id);
      if (!target) throw notFound404();
      if (!target.parentId) {
        if (target.deleted && liveReplies(target.id).length === 0) throw notFound404();
        return { comment: commentDto(target), reply: null };
      }
      if (target.deleted) throw notFound404();
      const parent = db.comments.find((c) => c.id === target.parentId);
      if (!parent) throw notFound404();
      return { comment: commentDto(parent), reply: commentDto(target) };
    },
  },
  {
    method: "GET",
    path: "/api/v1/feeds/:id/comments/:commentId/replies",
    // 답글 페이지(오래된순, limit 1~50). 삭제된 답글은 빠짐
    handler: ({ params, query }) => {
      postOr404(params.id);
      const parent = db.comments.find((c) => c.id === params.commentId && c.postId === params.id);
      if (!parent) throw new HttpError(404, "COMMENT_NOT_FOUND", "댓글을 찾을 수 없습니다");
      return commentPage(liveReplies(parent.id), query);
    },
  },
  {
    method: "POST",
    path: "/api/v1/feeds/:id/comments",
    handler: ({ params, body }) => {
      postOr404(params.id);
      const content = String(body?.content ?? "").trim();
      if (!content) throw new HttpError(400, "EMPTY", "댓글 내용을 입력해 주세요.");
      ensureNotHidden(db.comments.find((c) => c.id === body?.parentId));
      const comment = {
        id: nextId("cm"),
        postId: params.id,
        authorId: ME_ID,
        parentId: body?.parentId ?? null,
        content,
        deleted: false,
        createdAt: new Date().toISOString(),
      };
      db.comments.push(comment);
      return commentDto(comment);
    },
  },
  {
    method: "PUT",
    path: "/api/v1/feeds/:id/comments/:commentId",
    handler: ({ params, body }) => {
      postOr404(params.id);
      const idx = db.comments.findIndex((c) => c.id === params.commentId && c.postId === params.id);
      if (idx === -1) throw new HttpError(404, "COMMENT_NOT_FOUND", "댓글을 찾을 수 없습니다.");
      if (db.comments[idx].authorId !== ME_ID) throw new HttpError(403, "COMMENT_NOT_OWNER", "본인 댓글만 수정할 수 있습니다.");
      ensureNotHidden(db.comments[idx]);
      const content = String(body?.content ?? "").trim();
      if (!content) throw new HttpError(400, "EMPTY", "댓글 내용을 입력해 주세요.");
      db.comments[idx] = { ...db.comments[idx], content };
      return commentDto(db.comments[idx]);
    },
  },
  {
    method: "DELETE",
    path: "/api/v1/feeds/:id/comments/:commentId",
    handler: ({ params }) => {
      postOr404(params.id);
      const idx = db.comments.findIndex((c) => c.id === params.commentId && c.postId === params.id);
      if (idx === -1) throw new HttpError(404, "COMMENT_NOT_FOUND", "댓글을 찾을 수 없습니다.");
      if (db.comments[idx].authorId !== ME_ID) throw new HttpError(403, "COMMENT_NOT_OWNER", "본인 댓글만 삭제할 수 있습니다.");
      const commentId = params.commentId;
      const hasReplies = db.comments.some((c) => c.parentId === commentId && !c.deleted);
      if (hasReplies) {
        // 살아있는 대댓글이 있으면 소프트 삭제 (목록에 "삭제된 댓글입니다"로 남음)
        db.comments[idx] = { ...db.comments[idx], deleted: true, content: null };
      } else {
        // 대댓글이 없으면 목록에서 제거
        db.comments = db.comments.filter((c) => c.id !== commentId);
      }
      // 백엔드처럼 204 (본문 없음)
      return undefined;
    },
  },
];
