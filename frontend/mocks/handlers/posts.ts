import { canView, db, findPlace, findUser, isFollowing, ME_ID, nextId, placeDto, postDto, userDto } from "../db.ts";
import { HttpError, notFound, type Route } from "../router.ts";
import { attachablePhotoUrls } from "./media.ts";

const postOr404 = (id: string) => {
  const post = db.posts.find((p) => p.id === id);
  if (!post || !canView(post.authorId, post.visibility)) return notFound("게시물");
  return post;
};

/**
 * 피드에 보이는 게시물 (최신순). 목록과 지도가 같은 기준을 씁니다.
 * - following: 나와 내가 팔로우하는 사람의 게시물 (볼 수 있는 것만)
 * - recommended: 다른 사람의 전체 공개 게시물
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

  if (!region) return posts;

  // 쉼표 구분 다중 지역. 게시물 장소가 선택된 지역 중 하나라도 startsWith이면 포함
  const regions = region.split(",").filter(Boolean);
  if (regions.length === 0) return posts;

  return posts.filter((p) =>
    p.photos.some((ph) => {
      if (!ph.placeId) return false;
      const place = findPlace(ph.placeId);
      return place && regions.some((r) => place.region?.startsWith(r));
    }),
  );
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

/** 백엔드 CommentResponse 모양 (작성자 요약 · 답글 수 · 삭제면 본문 없음) */
const commentDto = (c: MockComment) => ({
  ...c,
  deleted: c.deleted ?? false,
  content: c.deleted ? null : c.content,
  replyCount: c.parentId ? 0 : liveReplies(c.id).length,
  author: userDto(findUser(c.authorId)!),
});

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
        for (const ph of post.photos) {
          if (!ph.placeId) continue;
          const list = byPlace.get(ph.placeId) ?? [];
          if (!list.includes(post.id)) list.push(post.id);
          byPlace.set(ph.placeId, list);
        }
      }
      return [...byPlace.entries()].map(([placeId, postIds]) => ({
        place: placeDto(findPlace(placeId)!),
        postIds,
        postCount: postIds.length,
      }));
    },
  },
  { method: "GET", path: "/api/v1/feeds/:id", handler: ({ params }) => postDto(postOr404(params.id)) },
  {
    method: "POST",
    path: "/api/v1/feeds",
    delay: 600,
    handler: ({ body }) => {
      // 백엔드 CreateFeedRequest와 같음 (#308): sections[{ placeId, content, mediaFileIds }](장소 10곳, 사진 합쳐 10장)
      // 예전 mediaFileIds(장소 없음)도 받음. 확인 순서: 개수 · null(400) → 중복(400) → 장소(404) → 사진 확인(404 · 409 · 400) → 다른 게시물 사용(409)
      type SectionInput = { placeId?: string | null; content?: string | null; mediaFileIds?: unknown[] };
      const sections: SectionInput[] | null = Array.isArray(body?.sections) ? body.sections : null;
      // 본문: 백엔드처럼 나누기를 끄면 게시물 본문 필수 · 장소 본문 거절, 켜면 게시물 본문 거절 · 장소 본문 모두 필수 (400)
      const split = body?.splitContent === true;
      if (split) {
        if (body?.content != null) throw new HttpError(400, "INVALID_INPUT", "본문 나누기를 켜면 content는 보내지 않아요. 카드마다 본문을 써 주세요.");
        if (!sections?.every((sec) => String(sec.content ?? "").trim())) {
          throw new HttpError(400, "FEED_SECTION_CONTENT_REQUIRED", "본문 나누기를 켜면 카드마다 본문을 써 주세요.");
        }
      } else {
        if (!String(body?.content ?? "").trim()) throw new HttpError(400, "INVALID_INPUT", "내용은 필수입니다.");
        if (sections?.some((sec) => sec.content != null)) {
          throw new HttpError(400, "FEED_SECTION_CONTENT_NOT_ALLOWED", "본문 나누기를 끄면 카드 본문은 보내지 않아요.");
        }
      }
      if (sections && (sections.length < 1 || sections.length > 10)) {
        throw new HttpError(400, "INVALID_INPUT", "장소 카드는 1개 이상 10개까지 만들 수 있어요.");
      }
      const ids: unknown[] = sections
        ? sections.flatMap((sec) => (Array.isArray(sec.mediaFileIds) ? sec.mediaFileIds : []))
        : Array.isArray(body?.mediaFileIds) ? body.mediaFileIds : [];
      if (ids.length > 10 || ids.some((id) => typeof id !== "number")) {
        throw new HttpError(400, "FEED_PHOTO_LIMIT_EXCEEDED", "사진은 게시물 전체에서 10장까지 올릴 수 있어요.");
      }
      const mediaFileIds = ids as number[];
      if (new Set(mediaFileIds).size !== mediaFileIds.length) {
        throw new HttpError(400, "FEED_PHOTO_DUPLICATED", "같은 사진을 두 번 올릴 수 없어요.");
      }
      // 장소: 없는 장소면 백엔드처럼 404 (사진마다 그 사진이 속한 장소를 붙임)
      const photoPlaceIds: (string | null)[] = sections
        ? sections.flatMap((sec) => (Array.isArray(sec.mediaFileIds) ? sec.mediaFileIds : []).map(() => sec.placeId ?? null))
        : mediaFileIds.map(() => null);
      for (const placeId of sections?.map((sec) => sec.placeId ?? null) ?? []) {
        if (placeId && !findPlace(placeId)) throw new HttpError(404, "PLACE_NOT_FOUND", "장소를 찾을 수 없습니다");
      }
      const urls = attachablePhotoUrls(ME_ID, mediaFileIds);
      if (db.posts.some((p) => p.photos.some((ph) => urls.includes(ph.url)))) {
        throw new HttpError(409, "FEED_PHOTO_IN_USE", "이미 다른 게시물에 올린 사진이에요. 사진을 새로 올려 주세요.");
      }
      const post = {
        id: nextId("post"),
        authorId: ME_ID,
        // 사진마다 그 사진이 속한 장소 (#308). 사진 없는 장소 · 장소별 한마디는 mock에 아직 저장하지 않음 (보여 주기 PR에서)
        photos: urls.map((url, i) => ({ url, placeId: photoPlaceIds[i] ?? null })),
        // 나누기를 켜면 백엔드처럼 장소 본문을 빈 줄로 이어 게시물 본문으로
        content: split ? (sections ?? []).map((sec) => String(sec.content).trim()).join("\n\n") : String(body.content ?? ""),
        visibility: body.visibility ?? "PUBLIC",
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
