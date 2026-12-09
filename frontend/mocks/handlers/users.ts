import {
  byCollectionOrder,
  canView,
  canReadCollection,
  findUser,
  collectionDto,
  db,
  findPlace,
  findUserByName,
  isBlocking,
  isFollowing,
  ME_ID,
  placeDto,
  postDto,
  userDto,
  usernameChangeableAt,
} from "../db.ts";
import { HttpError, notFound, RawResponse, type Route } from "../router.ts";
import { requireUser, isUsernameTaken, USERNAME_PATTERN } from "./auth.ts";
import { ensureProfilePhoto } from "./media.ts";

const userOr404 = (username: string) => findUserByName(username) ?? notFound("사용자");

/**
 * 팔로워 · 팔로잉 목록 (#358). 백엔드 FollowListQueryService와 같은 규칙입니다.
 * - 상대만 나를 차단했으면 404 USER_NOT_FOUND, 내가 차단했으면 빈 목록
 * - 나와 차단 사이인 회원은 목록에서 빼고, 최근 팔로우순(나중에 넣은 것이 먼저)
 */
function followList(username: string, kind: "followers" | "following") {
  const user = findUserByName(username);
  if (!user || (user.id !== ME_ID && isBlocking(user.id, ME_ID) && !isBlocking(ME_ID, user.id))) {
    throw new HttpError(404, "USER_NOT_FOUND", "사용자를 찾을 수 없어요.");
  }
  if (user.id !== ME_ID && isBlocking(ME_ID, user.id)) return [];
  const ids =
    kind === "followers"
      ? db.follows.filter(([, b]) => b === user.id).map(([a]) => a)
      : db.follows.filter(([a]) => a === user.id).map(([, b]) => b);
  return ids
    .reverse()
    .filter((id) => !isBlocking(ME_ID, id) && !isBlocking(id, ME_ID))
    .flatMap((id) => db.users.find((u) => u.id === id) ?? [])
    .map(userDto);
}

const ALL_CATEGORIES = ["CAFE", "RESTAURANT", "PHOTO_SPOT", "SHOP", "EXHIBITION", "STREET", "PARK", "ATTRACTION", "STATION", "ETC"];
const DEFAULT_MAP_CATEGORIES = ["CAFE", "RESTAURANT", "SHOP", "PARK", "PHOTO_SPOT", "EXHIBITION", "STREET"];

/** 저장 핀 팔레트 키와 기본값 (프론트 entities/place/pinColors.ts와 같게) */
const SAVED_PIN_COLORS = ["LIME", "WHITE", "GRAY", "AMBER", "FOREST", "ROSE", "VIOLET", "NAVY", "INK"];
const DEFAULT_SAVED_PIN_COLORS = { WANT_TO_GO: "LIME", VISITED: "GRAY" };
const VISIT_STATUSES = Object.keys(DEFAULT_SAVED_PIN_COLORS);

/** 시스템(카테고리) 핀 팔레트 키와 카테고리별 기본값 (프론트 entities/place/pinColors.ts와 같게) */
const SYSTEM_PIN_COLORS = ["ORANGE", "BROWN", "PINK", "PURPLE", "MAGENTA", "TEAL", "GREEN", "INDIGO", "SLATE", "GRAY"];
const DEFAULT_SYSTEM_PIN_COLORS = {
  RESTAURANT: "ORANGE", CAFE: "BROWN", SHOP: "PINK", EXHIBITION: "PURPLE", PHOTO_SPOT: "MAGENTA",
  ATTRACTION: "TEAL", PARK: "GREEN", STATION: "INDIGO", STREET: "SLATE", ETC: "GRAY",
};

const INVALID = Symbol("invalid");

/** 키가 keys와 정확히 같고 값이 모두 colors 안에 있으면 그 맵, 없으면(undefined) undefined, 그 밖은 INVALID */
function colorMap(value: unknown, keys: readonly string[], colors: readonly string[]): Record<string, string> | undefined | typeof INVALID {
  if (value === undefined) return undefined;
  if (!value || typeof value !== "object" || Array.isArray(value)) return INVALID;
  const entries = Object.entries(value as Record<string, unknown>);
  const valid = entries.length === keys.length && keys.every((k) => colors.includes((value as Record<string, unknown>)[k] as string));
  return valid ? Object.fromEntries(keys.map((k) => [k, (value as Record<string, string>)[k]])) : INVALID;
}

export const userRoutes: Route[] = [
  { method: "GET", path: "/api/v1/me", handler: (ctx) => userDto(findUser(requireUser(ctx))!) },
  {
    /** 프로필 사진 바꾸기 (백엔드 PUT /me/profile-image, #459). 내가 올리고 확인이 끝난 PROFILE_IMAGE만 */
    method: "PUT",
    path: "/api/v1/me/profile-image",
    handler: (ctx) => {
      const me = findUser(requireUser(ctx))!;
      const raw = ctx.body?.mediaId;
      const id = typeof raw === "string" && /^\d+$/.test(raw.trim()) ? Number(raw) : NaN;
      if (!Number.isSafeInteger(id) || id <= 0) throw new HttpError(400, "INVALID_INPUT", "입력값을 확인해 주세요.");
      me.profileImageUrl = ensureProfilePhoto(me.id, id);
      return userDto(me);
    },
  },
  {
    /** 기본 이미지로 (백엔드 DELETE /me/profile-image, #459). 원래 없어도 200 */
    method: "DELETE",
    path: "/api/v1/me/profile-image",
    handler: (ctx) => {
      const me = findUser(requireUser(ctx))!;
      me.profileImageUrl = null;
      return userDto(me);
    },
  },
  {
    /**
     * 프로필 수정. 백엔드(PATCH /me)와 같은 규칙입니다.
     * - 보낸 항목만 바꿉니다. null · 빈 값이면 지웁니다(아이디는 지울 수 없음).
     * - 아이디: 형식 → 지금과 같으면 그대로(14일 제한도 시작하지 않음) → 사용 중 · 예약어 → 14일 제한 순서로 확인
     * - 항목을 모두 확인한 뒤 한 번에 반영합니다. 하나라도 틀리면 아무것도 바뀌지 않습니다.
     */
    method: "PATCH",
    path: "/api/v1/me",
    handler: ({ body }) => {
      const me = db.users.find((u) => u.id === ME_ID)!;
      const has = (key: string) => body !== null && typeof body === "object" && key in body;
      const text = (value: unknown, max: number, code: string, message: string) => {
        if (value !== null && typeof value !== "string") throw new HttpError(400, "INVALID_INPUT", "입력값을 확인해 주세요.");
        const trimmed = (value ?? "").trim();
        if ([...trimmed].length > max) throw new HttpError(400, code, message);
        return trimmed;
      };

      let username = me.username;
      let usernameChanged = false;
      if (has("username")) {
        const value = typeof body.username === "string" ? body.username.trim().toLowerCase() : null;
        if (value === null || !USERNAME_PATTERN.test(value)) {
          throw new HttpError(400, "INVALID_USERNAME", "아이디는 영문으로 시작하는 3~20자로, 영문 소문자 · 숫자 · 밑줄(_) · 마침표(.)만 쓸 수 있어요.");
        }
        if (value !== me.username.toLowerCase()) {
          if (isUsernameTaken(value, me.id)) throw new HttpError(409, "USERNAME_TAKEN", "이미 사용 중인 아이디예요.");
          if (usernameChangeableAt(me)) throw new HttpError(409, "USERNAME_CHANGE_TOO_SOON", "아이디는 14일에 한 번만 바꿀 수 있어요.");
          username = value;
          usernameChanged = true;
        }
      }
      const name = has("name") ? text(body.name, 20, "INVALID_NAME", "이름은 20자까지 쓸 수 있어요.") || null : undefined;
      const bio = has("bio") ? text(body.bio, 150, "INVALID_BIO", "소개는 150자까지 쓸 수 있어요.") : undefined;
      const region = has("region") ? text(body.region, 20, "INVALID_REGION", "활동 지역은 20자까지 쓸 수 있어요.") : undefined;

      // 모두 통과했을 때만 반영
      if (usernameChanged) {
        me.username = username;
        me.usernameChangedAt = new Date().toISOString();
      }
      if (name !== undefined) me.name = name;
      if (bio !== undefined) me.bio = bio;
      if (region !== undefined) me.region = region;
      // 표시 이름(관리자 화면용) = 이름 ?? 아이디(username). fixture처럼 name이 undefined면 기존 nickname을 이름으로 봅니다.
      me.nickname = (me.name === undefined ? me.nickname : me.name) ?? me.username;
      return userDto(me);
    },
  },
  {
    /** 내 지도 카테고리 칩: 보이는 카테고리를 순서대로 */
    method: "GET",
    path: "/api/v1/me/map-categories",
    handler: () => ({ categories: db.mapCategories[ME_ID] ?? DEFAULT_MAP_CATEGORIES }),
  },
  {
    method: "PUT",
    path: "/api/v1/me/map-categories",
    handler: ({ body }) => {
      const list: unknown = body?.categories;
      if (!Array.isArray(list) || list.some((c) => !ALL_CATEGORIES.includes(c)) || new Set(list).size !== list.length) {
        throw new HttpError(400, "INVALID_MAP_CATEGORIES", "카테고리 설정을 확인해 주세요.");
      }
      db.mapCategories[ME_ID] = list;
      return { categories: list };
    },
  },
  {
    /** 지도 핀 색 설정. saved: 방문 상태별 저장 핀 색, system: 카테고리별 시스템 핀 색 (모두 팔레트 키) */
    method: "GET",
    path: "/api/v1/me/pin-colors",
    handler: () => ({
      saved: db.savedPinColors[ME_ID] ?? DEFAULT_SAVED_PIN_COLORS,
      system: db.systemPinColors[ME_ID] ?? DEFAULT_SYSTEM_PIN_COLORS,
    }),
  },
  {
    /**
     * 보낸 쪽(saved · system)만 바꿉니다. 둘 다 없거나, 키가 빠지거나 모르는 키 · 색이 있으면 400
     * saved는 두 방문 상태, system은 모든 카테고리를 함께 보냅니다.
     */
    method: "PUT",
    path: "/api/v1/me/pin-colors",
    handler: ({ body }) => {
      const saved = colorMap(body?.saved, VISIT_STATUSES, SAVED_PIN_COLORS);
      const system = colorMap(body?.system, ALL_CATEGORIES, SYSTEM_PIN_COLORS);
      if (saved === INVALID || system === INVALID || (!saved && !system)) {
        throw new HttpError(400, "BAD_PIN_COLORS", "핀 색 설정을 확인해 주세요.");
      }
      if (saved) db.savedPinColors[ME_ID] = saved;
      if (system) db.systemPinColors[ME_ID] = system;
      return {
        saved: db.savedPinColors[ME_ID] ?? DEFAULT_SAVED_PIN_COLORS,
        system: db.systemPinColors[ME_ID] ?? DEFAULT_SYSTEM_PIN_COLORS,
      };
    },
  },
  {
    method: "GET",
    path: "/api/v1/users/:username",
    handler: ({ params }) => userDto(userOr404(params.username)),
  },
  {
    method: "GET",
    path: "/api/v1/users/:username/feeds",
    handler: ({ params, query }) => {
      const user = userOr404(params.username);
      // 백엔드 FeedPageResponse와 같은 커서 페이지 모양. limit(1~50)씩 나눠 줘서 여러 페이지 상황을 재현함
      // cursor는 피드 목록 mock과 같이 다음 페이지 시작 인덱스 (숫자)
      const all = db.posts
        .filter((p) => p.authorId === user.id && canView(p.authorId, p.visibility))
        .sort((a, b) => b.createdAt.localeCompare(a.createdAt));
      const limit = Math.min(50, Math.max(1, Number(query.get("limit") ?? "30")));
      const startIdx = query.get("cursor") ? Number(query.get("cursor")) : 0;
      const feeds = all.slice(startIdx, startIdx + limit).map(postDto);
      const hasNext = startIdx + limit < all.length;
      // 백엔드처럼 cursor는 문자열 (#200)
      return { feeds, nextCursor: hasNext ? String(startIdx + limit) : null, hasNext };
    },
  },
  {
    method: "GET",
    path: "/api/v1/users/:username/collections",
    includeErrorStatus: true,
    handler: (ctx) => {
      const viewer = requireUser(ctx);
      const user = userOr404(ctx.params.username);
      return db.collections
        .filter((c) => c.ownerId === user.id && !c.hiddenAt && canReadCollection(c, viewer))
        // 백엔드처럼 주인이 정한 순서 (#584)
        .sort(byCollectionOrder)
        .map((c) => collectionDto(c, viewer));
    },
  },
  {
    /**
     * 방문 지도: 이 사용자의 게시물에 연결된 장소. 내가 볼 수 있는 게시물만 포함합니다(백엔드 #360과 같음).
     * 저장 장소(내 지도)와는 별개이며, 장소는 최근 게시물 순, postIds는 최신 게시물부터입니다. 차단 사이면 빈 목록입니다.
     */
    method: "GET",
    path: "/api/v1/users/:username/places",
    handler: ({ params }) => {
      const user = userOr404(params.username);
      if (isBlocking(ME_ID, user.id) || isBlocking(user.id, ME_ID)) return [];
      const byPlace = new Map<string, string[]>();
      const posts = db.posts
        .filter((p) => p.authorId === user.id && canView(p.authorId, p.visibility))
        .sort((a, b) => b.createdAt.localeCompare(a.createdAt));
      for (const post of posts) {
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
  {
    method: "GET",
    path: "/api/v1/users/:username/followers",
    handler: ({ params }) => followList(params.username, "followers"),
  },
  {
    method: "GET",
    path: "/api/v1/users/:username/following",
    handler: ({ params }) => followList(params.username, "following"),
  },
  {
    method: "POST",
    path: "/api/v1/users/:username/follow",
    handler: ({ params }) => {
      const user = userOr404(params.username);
      // 백엔드와 같은 계약: 자기 자신 400, 이미 팔로우 409, 성공 201 본문 없음
      if (user.id === ME_ID) throw new HttpError(400, "CANNOT_FOLLOW_SELF", "자기 자신은 팔로우할 수 없습니다");
      if (isFollowing(ME_ID, user.id)) throw new HttpError(409, "ALREADY_FOLLOWING", "이미 팔로우한 사용자입니다");
      db.follows.push([ME_ID, user.id]);
      return new RawResponse(201, {});
    },
  },
  {
    method: "DELETE",
    path: "/api/v1/users/:username/follow",
    handler: ({ params }) => {
      const user = userOr404(params.username);
      // 백엔드와 같은 계약: 팔로우하지 않았으면 404, 성공 204 본문 없음
      if (!isFollowing(ME_ID, user.id)) throw new HttpError(404, "FOLLOW_NOT_FOUND", "팔로우 관계를 찾을 수 없습니다");
      db.follows = db.follows.filter(([a, b]) => !(a === ME_ID && b === user.id));
      return undefined;
    },
  },
  {
    method: "GET",
    path: "/api/v1/me/blocks",
    handler: ({ query }) => {
      // 백엔드와 같은 계약 (#179): 최근 차단순 커서 페이지 { users, nextCursor, hasNext }, limit 1~50 필수
      const limit = Number(query.get("limit"));
      if (!Number.isInteger(limit) || limit < 1 || limit > 50) {
        throw new HttpError(400, "INVALID_INPUT", "limit은 1 이상 50 이하여야 합니다");
      }
      // cursor는 차단 기록의 위치(1부터, 오래된 순). 최근 차단이 앞에 오도록 뒤에서부터 읽음
      const mine = db.blocks.map((b, i) => ({ blocked: b[1], cursor: i + 1 })).filter((_, i) => db.blocks[i][0] === ME_ID).reverse();
      const before = query.get("cursor") ? Number(query.get("cursor")) : Infinity;
      const rows = mine.filter((r) => r.cursor < before);
      const page = rows.slice(0, limit);
      const hasNext = rows.length > limit;
      return {
        users: page.map((r) => {
          const u = db.users.find((x) => x.id === r.blocked)!;
          // mock은 차단 시각을 저장하지 않아 지금 시각으로 보냄
          return { id: u.id, username: u.username, nickname: u.nickname, profileImageUrl: u.profileImageUrl, blockedAt: new Date().toISOString() };
        }),
        nextCursor: hasNext ? page[page.length - 1].cursor : null,
        hasNext,
      };
    },
  },
  {
    method: "POST",
    path: "/api/v1/users/:username/block",
    handler: ({ params }) => {
      const user = userOr404(params.username);
      // 백엔드와 같은 계약 (#179): 자기 자신 400, 이미 차단 409, 성공 201 본문 없음. 서로의 팔로우를 끊음
      if (user.id === ME_ID) throw new HttpError(400, "CANNOT_BLOCK_SELF", "자기 자신은 차단할 수 없습니다");
      if (isBlocking(ME_ID, user.id)) throw new HttpError(409, "ALREADY_BLOCKED", "이미 차단된 회원입니다");
      db.blocks.push([ME_ID, user.id]);
      db.follows = db.follows.filter(([a, b]) => !((a === ME_ID && b === user.id) || (a === user.id && b === ME_ID)));
      return new RawResponse(201, {});
    },
  },
  {
    method: "DELETE",
    path: "/api/v1/users/:username/block",
    handler: ({ params }) => {
      const user = userOr404(params.username);
      // 백엔드와 같은 계약: 내가 차단하지 않았으면 404, 성공 204 본문 없음. 끊긴 팔로우는 되살리지 않음
      if (!isBlocking(ME_ID, user.id)) throw new HttpError(404, "BLOCK_NOT_FOUND", "차단 관계를 찾을 수 없습니다");
      db.blocks = db.blocks.filter(([a, b]) => !(a === ME_ID && b === user.id));
      return undefined;
    },
  },
];
