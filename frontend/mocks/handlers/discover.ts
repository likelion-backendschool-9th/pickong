import { currentUserId } from "./auth.ts";
import { canReadCollection, canView, collectionDto, db, findPlace, isBlocking, ME_ID, postDto, postPlaceIds, userDto } from "../db.ts";
import { isSearchType, searchCollections, searchPosts, searchUsers } from "../lib/search.ts";
import { HttpError, type Route } from "../router.ts";

/** 둘 중 한쪽이라도 다른 쪽을 차단했는지 */
const blockedBetween = (a: string, b: string) => isBlocking(a, b) || isBlocking(b, a);

export const discoverRoutes: Route[] = [
  {
    /**
     * 통합 검색: 사용자 · 게시물 · 컬렉션 (common 5.20). 장소는 지도 장소 검색(/places/search)에서 찾습니다.
     * 찾는 규칙은 mocks/lib/search.ts, 보이는 조건은 각 목록 화면과 같습니다.
     */
    method: "GET",
    path: "/api/v1/search",
    delay: 250,
    handler: (ctx) => {
      const { query } = ctx;
      const type = query.get("type");
      if (!isSearchType(type)) throw new HttpError(400, "INVALID_INPUT", "검색 대상을 확인해 주세요.");
      const q = query.get("q") ?? "";
      const viewerId = currentUserId(ctx);
      // 게시물 · 사용자는 다른 mock 목록처럼 로그인 정보가 없으면 기본 회원(ME_ID) 기준으로 봅니다.
      const me = viewerId ?? ME_ID;

      if (type === "user") {
        // 프로필과 같은 기준: 차단 사이(양방향) 제외
        const visible = db.users.filter((u) => u.id === me || !blockedBetween(me, u.id));
        return { type, items: searchUsers(visible, q).map(userDto) };
      }
      if (type === "post") {
        // 피드 목록과 같은 기준: 내 글 전부, 남의 글은 공개 범위 + 차단 사이 제외
        const docs = db.posts
          .filter((p) => p.authorId === me || (canView(p.authorId, p.visibility, me) && !blockedBetween(me, p.authorId)))
          .map((post) => ({
            id: post.id,
            createdAt: post.createdAt,
            texts: [
              post.content,
              ...(post.items ?? []).map((it) => (it.type === "NOTE" ? it.text : (it.caption ?? ""))),
            ],
            placeNames: postPlaceIds(post).map((id) => findPlace(id)?.name ?? ""),
            post,
          }));
        return { type, items: searchPosts(docs, q).map((doc) => postDto(doc.post)) };
      }
      // 프로필 컬렉션 탭과 같은 기준 + 탐색 비노출(isListed: false) 제외. 본인 것도 검색에는 나오지 않습니다.
      const visible = db.collections.filter((c) => (c.isListed ?? true) && canReadCollection(c, viewerId));
      return { type, items: searchCollections(visible, q).map((c) => collectionDto(c, viewerId)) };
    },
  },
];
