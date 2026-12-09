/**
 * Mock 서버의 메모리 저장소와 Row → DTO 변환.
 * 서버를 다시 시작하면 fixtures 상태로 초기화됩니다.
 */
import { collectionVersions } from "./fixtures/collectionVersions.ts";
import { collections, savedPlaces } from "./fixtures/collections.ts";
import { conversations, messages } from "./fixtures/messages.ts";
import { notifications } from "./fixtures/notifications.ts";
import { places } from "./fixtures/places.ts";
import { plans } from "./fixtures/plans.ts";
import { comments, posts } from "./fixtures/posts.ts";
import { storePlaces } from "./fixtures/storePlaces.ts";
import type {
  CollectionRow,
  PurchaseRow,
  PlaceRow,
  PlanRow,
  PostRow,
  SavedPlaceRow,
  UserRow,
  PostItemRow,
} from "./fixtures/types.ts";
import { follows, ME_ID, users } from "./fixtures/users.ts";

const clone = <T>(value: T): T => structuredClone(value);

export const db = {
  users: clone(users),
  follows: clone(follows),
  // 차단 [차단한 사람, 차단당한 사람] (#179). 예시 데이터는 없고 화면에서 차단하면 쌓임
  blocks: [] as [string, string][],
  // 게시물 · 저장 장소가 참조하는 예시 장소 뒤에 실제 상가 정보를 붙입니다.
  places: [...clone(places), ...storePlaces],
  posts: clone(posts),
  comments: clone(comments),
  savedPlaces: clone(savedPlaces),
  collections: clone(collections),
  creatorQualifications: {} as Record<string, "APPROVED" | "SUSPENDED">,
  collectionRestrictedUntil: {} as Record<string, number>,
  plans: clone(plans),
  notifications: clone(notifications),
  conversations: clone(conversations),
  messages: clone(messages),
  /** 유료 컬렉션 구매 기록 */
  purchases: [] as PurchaseRow[],
  /** 유료 컬렉션 별점. 컬렉션당 회원 하나. 환불이 끝나면 그 행을 지움 */
  ratings: [] as { collectionId: string; userId: string; score: number }[],
  /** 판매 버전 (구매 시점 스냅샷, 추가만) */
  collectionVersions: clone(collectionVersions),
  /** 사용자별 내 지도 카테고리 칩 설정 (보이는 것만, 순서대로). 없으면 기본값 */
  mapCategories: {} as Record<string, string[]>,
  /** 사용자별 저장 핀 색 (방문 상태 → 팔레트 키). 없으면 기본값 */
  savedPinColors: {} as Record<string, Record<string, string>>,
  /** 사용자별 시스템 핀 색 (카테고리 → 팔레트 키). 없으면 기본값 */
  systemPinColors: {} as Record<string, Record<string, string>>,
};

export { ME_ID };

/**
 * 컬렉션 순서 (백엔드 collections.sort_order, #584). 회원별로 0부터 작은 번호가 위입니다.
 * 예시 데이터는 번호가 없어 백엔드 마이그레이션처럼 최근에 만든 순서대로 채웁니다.
 */
for (const ownerId of new Set(db.collections.map((c) => c.ownerId))) {
  db.collections
    .filter((c) => c.ownerId === ownerId)
    .sort((a, b) => b.createdAt.localeCompare(a.createdAt))
    .forEach((c, i) => (c.sortOrder ??= i));
}

/** 컬렉션 목록 정렬 (백엔드 ORDER BY sort_order, id) */
export const byCollectionOrder = (a: CollectionRow, b: CollectionRow) =>
  (a.sortOrder ?? 0) - (b.sortOrder ?? 0) || a.id.localeCompare(b.id);

/** 새 컬렉션 번호: 그 회원의 마지막 번호 + 1 (맨 아래) */
export const nextCollectionOrder = (ownerId: string) =>
  Math.max(-1, ...db.collections.filter((c) => c.ownerId === ownerId).map((c) => c.sortOrder ?? 0)) + 1;

let seq = 1000;
export const nextId = (prefix: string) => `${prefix}-${++seq}`;

export const findUser = (id: string) => db.users.find((u) => u.id === id);
export const findUserByName = (username: string) => db.users.find((u) => u.username === username);
export const findPlace = (id: string) => db.places.find((p) => p.id === id);

export const isFollowing = (follower: string, following: string) =>
  db.follows.some(([a, b]) => a === follower && b === following);

export const isBlocking = (blocker: string, blocked: string) =>
  db.blocks.some(([a, b]) => a === blocker && b === blocked);

/** 보는 사람 기준으로 볼 수 있는지 (공개 / 팔로워 공개 / 비공개) */
export function canView(ownerId: string, visibility: string, viewerId = ME_ID) {
  if (ownerId === viewerId) return true;
  if (visibility === "PUBLIC") return true;
  if (visibility === "FOLLOWERS") return isFollowing(viewerId, ownerId);
  return false;
}

/** 아이디는 바꾼 뒤 14일 동안 다시 바꿀 수 없습니다 (백엔드 User.USERNAME_CHANGE_INTERVAL과 같음). */
export const USERNAME_CHANGE_INTERVAL_MS = 14 * 24 * 60 * 60 * 1000;

/** 다음 아이디 변경 가능 시각. 바꾼 적이 없거나 14일이 지났으면 null */
export function usernameChangeableAt(u: UserRow, now = Date.now()): string | null {
  if (!u.usernameChangedAt) return null;
  const at = new Date(u.usernameChangedAt).getTime() + USERNAME_CHANGE_INTERVAL_MS;
  return at > now ? new Date(at).toISOString() : null;
}

export function userDto(u: UserRow) {
  return {
    id: u.id,
    username: u.username,
    nickname: u.nickname,
    name: u.name === undefined ? u.nickname : u.name,
    profileImageUrl: u.profileImageUrl,
    bio: u.bio,
    region: u.region,
    // 백엔드 users.feed_count와 같은 규칙: 보는 사람과 상관없이 나만 보기(PRIVATE)를 뺀 글 수 (#233)
    postCount: db.posts.filter((p) => p.authorId === u.id && p.visibility !== "PRIVATE").length,
    followerCount: db.follows.filter(([, b]) => b === u.id).length,
    followingCount: db.follows.filter(([a]) => a === u.id).length,
    isFollowing: isFollowing(ME_ID, u.id),
    isBlocked: isBlocking(ME_ID, u.id),
    isCreator: !!u.isCreator,
    isMe: u.id === ME_ID,
    // 내 정보(GET · PATCH /me)에만 내려갑니다.
    ...(u.id === ME_ID ? { usernameChangeableAt: usernameChangeableAt(u) } : {}),
  };
}

export function placeDto(p: PlaceRow) {
  return {
    id: p.id,
    name: p.name,
    address: p.address,
    region: p.region,
    lat: p.lat,
    lng: p.lng,
    category: p.category,
    isCustom: p.isCustom,
    visibility: p.visibility,
    description: p.description,
    imageUrl: p.imageUrl,
    businessHours: p.businessHours,
  };
}

/** 게시물 항목(사진 · 텍스트). items가 없는 예전 mock 게시물은 사진만 */
const postItems = (p: PostRow): PostItemRow[] =>
  p.items ?? p.photos.map((ph) => ({ type: "PHOTO" as const, url: ph.url, placeId: ph.placeId, caption: null }));

/**
 * 게시물에 올린 장소 id (항목 순서, 중복 없음). 백엔드 feed_places처럼 사진 · 텍스트 항목의 장소를 모두 셉니다.
 * 게시물 응답 · 지역 필터 · 피드 지도 · 지도 범위 게시물 장소가 모두 이 기준을 씁니다
 */
export const postPlaceIds = (p: PostRow) =>
  [...new Set(postItems(p).map((it) => it.placeId).filter((id): id is string => !!id))];

export function postDto(p: PostRow) {
  const author = findUser(p.authorId)!;
  // 백엔드 FeedResponse와 같음 (#308 · #324): items는 사진 · 텍스트를 순서대로, 게시물 장소는 두 항목의 장소를 중복 없이
  const items = postItems(p);
  const placeIds = postPlaceIds(p);
  return {
    id: p.id,
    author: userDto(author),
    photos: items.flatMap((it) =>
      it.type === "PHOTO"
        ? [{ url: it.url, placeId: it.placeId, caption: it.caption, mediaFileId: p.authorId === ME_ID ? (it.mediaFileId ?? null) : null }]
        : [],
    ),
    items: items.map((it) =>
      it.type === "PHOTO"
        ? {
            type: "PHOTO",
            url: it.url,
            placeId: it.placeId,
            caption: it.caption,
            text: null,
            // 사진 id는 작성자 본인이 볼 때만 (백엔드 FeedViewService와 같음, #327). 예시 데이터는 id가 없어 null
            mediaFileId: p.authorId === ME_ID ? (it.mediaFileId ?? null) : null,
          }
        : { type: "NOTE", url: null, placeId: it.placeId, caption: null, text: it.text },
    ),
    places: placeIds.map((id) => placeDto(findPlace(id)!)),
    // 본문을 비운 게시물(사진마다 한마디 쓰기)은 백엔드처럼 null
    content: p.content.trim() ? p.content : null,
    splitContent: p.splitContent ?? false,
    visibility: p.visibility,
    likeCount: p.likeCount,
    commentCount: db.comments.filter((c) => c.postId === p.id && !c.deleted).length,
    isLiked: p.likedByMe,
    isBookmarked: p.bookmarkedByMe,
    createdAt: p.createdAt,
  };
}

export function savedPlaceDto(s: SavedPlaceRow) {
  return {
    id: s.id,
    place: placeDto(findPlace(s.placeId)!),
    // 백엔드처럼 내가 정한 컬렉션 순서 (#584)
    collectionIds: [...s.collectionIds].sort((a, b) => {
      const ca = db.collections.find((c) => c.id === a);
      const cb = db.collections.find((c) => c.id === b);
      return ca && cb ? byCollectionOrder(ca, cb) : 0;
    }),
    visitStatus: s.visitStatus,
    memo: s.memo,
    savedAt: s.savedAt,
    source: s.source.type === "COLLECTION" && db.collections.some((c) =>
      c.id === s.source.refId && c.ownerId !== s.ownerId && c.price != null)
      ? { type: "SEARCH", refId: null, label: "직접 저장" }
      : s.source,
    // 백엔드는 서명된 주소, mock은 mock 저장소 주소
    photo: s.photo ? { id: s.photo.id, url: s.photo.url, createdAt: s.photo.createdAt } : null,
    copiedFromPlaceId: findPlace(s.placeId)?.copiedFromPlaceId ?? null,
  };
}

export const hasPurchased = (collectionId: string, userId = ME_ID) =>
  // 환불이 끝난 구매는 열람 권한이 없어집니다.
  db.purchases.some((p) => p.userId === userId && p.collectionId === collectionId && p.status !== "REFUNDED");

/** 환불이 끝나지 않은 구매. 별점·판매 수 기준입니다. */
export function activePurchase(collectionId: string, userId: string) {
  return db.purchases.find((p) => p.userId === userId && p.collectionId === collectionId && p.status !== "REFUNDED");
}

/** 별점 평균(소수 한 자리)·인원과 환불되지 않은 구매 수. 저장 카운터를 두지 않습니다. */
export function collectionCommerce(collectionId: string) {
  const scores = db.ratings.filter((r) => r.collectionId === collectionId).map((r) => r.score);
  const ratingCount = scores.length;
  const ratingAverage = ratingCount === 0
    ? null
    : Math.round((scores.reduce((sum, score) => sum + score, 0) * 10) / ratingCount) / 10;
  const salesCount = db.purchases.filter((p) => p.collectionId === collectionId && p.status !== "REFUNDED").length;
  return { ratingAverage, ratingCount, salesCount };
}

/** 환불이 끝난 회원의 별점을 지웁니다. */
export function removeRating(collectionId: string, userId: string) {
  db.ratings = db.ratings.filter((r) => !(r.collectionId === collectionId && r.userId === userId));
}

export const isLockedCollection = (c: CollectionRow, viewerId: string | null) =>
  c.price != null && c.ownerId !== viewerId;

export function collectionMemberActive(userId: string) {
  return !!findUser(userId) && (db.collectionRestrictedUntil[userId] ?? 0) <= Date.now();
}

export function creatorQualification(userId: string) {
  return db.creatorQualifications[userId] ?? (findUser(userId)?.isCreator ? "APPROVED" : null);
}

export function canSellCollections(userId: string) {
  return collectionMemberActive(userId) && creatorQualification(userId) === "APPROVED";
}

export function canReadCollection(c: CollectionRow, viewerId: string | null) {
  if (!collectionMemberActive(c.ownerId)) return false;
  if (viewerId === c.ownerId) return true;
  return !c.hiddenAt && !(viewerId && (isBlocking(viewerId, c.ownerId) || isBlocking(c.ownerId, viewerId)))
    && (c.visibility === "PUBLIC" || (c.visibility === "FOLLOWERS" && !!viewerId && isFollowing(viewerId, c.ownerId)));
}

export function publicCollectionPlaceIds(c: CollectionRow) {
  return [...new Set(collectionPlaceIds(c))].filter((id) => findPlace(id)?.visibility === "PUBLIC");
}

export function pauseIneligibleSales(ownerId?: string) {
  for (const c of db.collections) {
    if ((!ownerId || ownerId === c.ownerId) && c.saleEnabled &&
      (c.price == null || c.visibility !== "PUBLIC" || !!c.hiddenAt ||
       !canSellCollections(c.ownerId) || publicCollectionPlaceIds(c).length < 3)) c.saleEnabled = false;
  }
}

/** 컬렉션에 담긴 장소 id. placeOrder 순서이고, placeOrder에 없는 장소는 저장한 순서대로 뒤에 붙습니다. */
export function collectionPlaceIds(c: CollectionRow) {
  const members = db.savedPlaces
    .filter((s) => s.ownerId === c.ownerId && s.collectionIds.includes(c.id))
    .map((s) => s.placeId);
  const order = c.placeOrder ?? [];
  const rank = (id: string) => {
    const i = order.indexOf(id);
    return i === -1 ? order.length : i;
  };
  // sort는 안정 정렬이라 같은 순위(placeOrder에 없음)끼리는 저장한 순서가 유지됨
  return members.sort((a, b) => rank(a) - rank(b));
}

export function collectionDto(c: CollectionRow, viewerId: string | null = null) {
  const owner = findUser(c.ownerId)!;
  const locked = isLockedCollection(c, viewerId);
  const publicPlaces = publicCollectionPlaceIds(c);
  const visible = collectionPlaceIds(c).filter((id) => {
    const place = findPlace(id);
    return place && (place.visibility === "PUBLIC" || (viewerId !== null && place.ownerId === viewerId));
  });
  const placeIds = locked ? publicPlaces.slice(0, 2) : visible;
  const firstImage = placeIds.map((id) => findPlace(id)?.imageUrl).find((url) => url?.trim()) ?? null;
  if (c.saleEnabled && (!canSellCollections(c.ownerId) || publicPlaces.length < 3 || c.hiddenAt)) c.saleEnabled = false;
  return {
    id: c.id,
    owner: { id: owner.id, username: owner.username, nickname: owner.nickname, profileImageUrl: owner.profileImageUrl },
    title: c.title,
    // 백엔드는 빈 설명을 null로 저장 · 응답
    description: c.description.trim() || null,
    coverImageUrl: locked ? firstImage : c.coverImageUrl ?? firstImage,
    visibility: c.visibility,
    pinColor: c.pinColor,
    pinIcon: c.pinIcon ?? null,
    isListed: c.isListed ?? true,
    placeCount: locked ? publicPlaces.length : collectionPlaceIds(c).length,
    isMine: c.ownerId === viewerId,
    price: c.price ?? null,
    saleStatus: c.price == null ? "FREE" : c.saleEnabled ? "ON_SALE" : "PAUSED",
    ...buyerPurchase(c.id, viewerId),
    isLocked: locked,
    ...collectionCommerce(c.id),
  };
}

/** Mock 구매 기록의 PAID만 백엔드 ACTIVE에 대응합니다. 환불 상태는 구매로 보지 않습니다. */
export function buyerPurchase(collectionId: string, viewerId: string | null) {
  const purchase = viewerId
    ? db.purchases.find((item) => item.userId === viewerId && item.collectionId === collectionId && (item.status == null || item.status === "PAID"))
    : undefined;
  return { isPurchased: purchase != null, purchaseId: purchase?.id ?? null, canPurchase: false };
}

export function planDto(p: PlanRow) {
  return {
    id: p.id,
    title: p.title,
    date: p.date,
    region: p.region,
    memo: p.memo,
    status: p.status,
    items: p.items.map((it) => ({
      id: it.id,
      place: placeDto(findPlace(it.placeId)!),
      fixedTime: it.fixedTime,
      visited: it.visited,
    })),
    // 저장한 실제 도보 구간 (#418). mock에는 카카오가 없어 늘 비어 있고, 화면은 직선 어림으로 그립니다.
    routeLegs: [],
  };
}

/** 두 좌표 사이 거리 (m) */
export function distanceMeters(a: { lat: number; lng: number }, b: { lat: number; lng: number }) {
  const R = 6_371_000;
  const toRad = (d: number) => (d * Math.PI) / 180;
  const dLat = toRad(b.lat - a.lat);
  const dLng = toRad(b.lng - a.lng);
  const h = Math.sin(dLat / 2) ** 2 + Math.cos(toRad(a.lat)) * Math.cos(toRad(b.lat)) * Math.sin(dLng / 2) ** 2;
  return 2 * R * Math.asin(Math.sqrt(h));
}
