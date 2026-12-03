import { randomUUID } from "node:crypto";
import {
  canView,
  collectionDto,
  collectionPlaceIds,
  db,
  distanceMeters,
  findPlace,
  findUser,
  hasPurchased,
  isBlocking,
  isLockedCollection,
  ME_ID,
  nextId,
  placeDto,
  savedPlaceDto,
} from "../db.ts";
import type { CollectionRow, SavedPlaceRow } from "../fixtures/types.ts";
import { PLACE_CATEGORIES } from "../lib/placeCategories.ts";
import { currentUserId } from "./auth.ts";
import { canSubmitPlace } from "./placeSubmissions.ts";
import { deleteSavedPlaceMedia, ensureSavedPlacePhoto } from "./media.ts";
import { clusterPlaces, inBounds, listPlaces } from "../lib/placeMap.ts";
import { searchPlaces } from "../lib/placeSearch.ts";
import { HttpError, notFound, RawResponse, type Route } from "../router.ts";

/**
 * 내가 볼 수 있는 게시물에 올라간 장소인지 (#312, 백엔드 SourceVisibilitySql.placeOnReadableFeed와 같은 기준).
 * 내 장소는 기본 비공개지만 게시물에 올리면 그 게시물의 공개 범위를 따릅니다. 차단 사이(양방향)면 작성자 본인 글이 아닌 한 못 봅니다.
 */
const onReadablePost = (placeId: string) =>
  db.posts.some(
    (post) =>
      post.photos.some((ph) => ph.placeId === placeId)
      && (post.authorId === ME_ID
        || (!isBlocking(ME_ID, post.authorId) && !isBlocking(post.authorId, ME_ID) && canView(post.authorId, post.visibility))),
  );

/** 상세 · 저장 대상: 공개 장소, 내가 만든 장소, 또는 내가 볼 수 있는 게시물에 올라간 장소 */
const placeOr404 = (id: string) => {
  const place = findPlace(id);
  if (!place || !(canView(place.ownerId ?? "", place.visibility) || onReadablePost(place.id))) return notFound("장소");
  return place;
};

function weeklyHours(hours: { open: string; close: string; closedDays: number[] } | null) {
  if (!hours) return [];
  const minutes = (value: string) => {
    const [hour, minute] = value.split(":").map(Number);
    return hour * 60 + minute;
  };
  const openTime = minutes(hours.open);
  const close = minutes(hours.close);
  const closeTime = close <= openTime ? close + 1440 : close;
  return Array.from({ length: 7 }, (_, dayOfWeek) => hours.closedDays.includes(dayOfWeek)
    ? { dayOfWeek, openTime: 0, closeTime: 0, closed: true }
    : { dayOfWeek, openTime, closeTime, closed: false });
}

const mySaved = (ownerId = ME_ID) => db.savedPlaces.filter((s) => s.ownerId === ownerId);

/** 백엔드처럼 새로 만든 것은 201 */
const json201 = (data: unknown) =>
  new RawResponse(201, { "Content-Type": "application/json; charset=utf-8" }, JSON.stringify(data));

const collectionOr404 = (id: string) => {
  const c = db.collections.find((col) => col.id === id);
  if (!c || !canView(c.ownerId, c.visibility)) return notFound("컬렉션");
  return c;
};

/** 유료 컬렉션 미리보기로 보여 줄 장소 수 */
const PREVIEW_COUNT = 2;
const PRICE_MIN = 500;
const PRICE_MAX = 50000;
/** 백엔드 Collection.MAX_TITLE_LENGTH · MAX_DESCRIPTION_LENGTH와 같음 (글자 = 코드 포인트) */
const COLLECTION_TITLE_MAX = 30;
const COLLECTION_DESCRIPTION_MAX = 200;
const VISIBILITIES: unknown[] = ["PUBLIC", "FOLLOWERS", "PRIVATE"];
/** 백엔드 PinColor와 같은 값. 정하지 않으면 GREEN (ERD 기본값) */
const PIN_COLORS: unknown[] = ["LIME", "GREEN", "BROWN"];

/** 백엔드 컬렉션 목록과 같은 순서: 만든 시각 최신순 */
const newestFirst = (rows: CollectionRow[]) => [...rows].sort((a, b) => b.createdAt.localeCompare(a.createdAt));

/**
 * 가격 검사: 크리에이터의 전체 공개 컬렉션만 유료로 설정할 수 있습니다.
 * 없음/0이면 무료(null). 500~50,000원, 100원 단위.
 */
function parsePrice(raw: unknown, visibility: string): number | null {
  if (raw === undefined || raw === null || raw === 0 || raw === "") return null;
  const me = db.users.find((u) => u.id === ME_ID);
  if (!me?.isCreator) throw new HttpError(403, "NOT_CREATOR", "크리에이터만 유료 컬렉션을 만들 수 있어요.");
  if (visibility !== "PUBLIC") throw new HttpError(400, "PAID_MUST_BE_PUBLIC", "유료 컬렉션은 전체 공개로만 판매할 수 있어요.");
  const price = Number(raw);
  if (!Number.isInteger(price) || price < PRICE_MIN || price > PRICE_MAX || price % 100 !== 0) {
    throw new HttpError(400, "BAD_PRICE", `가격은 ${PRICE_MIN.toLocaleString()}원 ~ ${PRICE_MAX.toLocaleString()}원, 100원 단위로 정해 주세요.`);
  }
  return price;
}

/** 한 번에 담을 수 있는 장소 수 (백엔드 CollectionCommandService.MAX_PLACES_PER_ADD와 같음) */
const MAX_PLACES_PER_ADD = 100;

/** 문자열 목록에서 중복을 뺀 것 (처음 나온 순서 유지). 목록이 아니면 빈 목록 */
const distinctStrings = (value: unknown): string[] =>
  Array.isArray(value) ? [...new Set(value.filter((v): v is string => typeof v === "string"))] : [];

const myCollectionOr404 = (id: string) => {
  const c = collectionOr404(id);
  if (c.ownerId !== ME_ID) throw new HttpError(403, "COLLECTION_NOT_OWNER", "내 컬렉션만 수정 · 삭제할 수 있어요.");
  return c;
};

const assertMyCollections = (ids: string[]) => {
  for (const id of ids) myCollectionOr404(id);
};

export const placeRoutes: Route[] = [
  {
    /**
     * 지도 범위 안의 장소 (일반 지도처럼 주변 장소 표시용). bbox=서,남,동,북 · category(선택)
     * 좌표가 많으면 백엔드처럼 격자로 묶어 clusters로 돌려줍니다 (mocks/lib/placeMap.ts).
     * cluster=false면 묶지 않은 목록(이름순 최대 500곳)을 places로만 돌려줍니다.
     * system=true면 출처가 SYSTEM인 장소만, false면 SYSTEM이 아닌 장소만 (mock에서는 직접 등록하지 않은 장소를 SYSTEM으로 봅니다).
     */
    method: "GET",
    path: "/api/v1/places",
    handler: ({ query }) => {
      const [west, south, east, north] = (query.get("bbox") ?? "").split(",").map(Number);
      if ([west, south, east, north].some((n) => !Number.isFinite(n))) throw new HttpError(400, "BAD_BBOX", "지도 범위를 확인해 주세요.");
      if (south > north || west > east) throw new HttpError(400, "BAD_BBOX", "지도 범위를 확인해 주세요.");
      const bounds = { west, south, east, north };
      const category = query.get("category");
      const system = query.get("system");
      const inView = db.places
        .filter((p) => inBounds(p, bounds))
        .filter((p) => !category || p.category === category)
        .filter((p) => system === null || (system === "true") === !p.isCustom)
        .filter((p) => p.visibility === "PUBLIC");
      if (query.get("cluster") === "false") return { places: listPlaces(inView).map(placeDto), clusters: [] };
      const { places, clusters } = clusterPlaces(inView, bounds);
      return { places: places.map(placeDto), clusters };
    },
  },
  {
    method: "GET",
    path: "/api/v1/places/search",
    delay: 250,
    handler: ({ query }) => {
      const q = (query.get("q") ?? "").trim().replace(/\s+/g, "");
      if (!q) return [];
      const candidates = db.places
        .filter((p) => p.category !== "STATION" || q.includes("역"))
        .filter((p) => canView(p.ownerId ?? "", p.visibility));
      return searchPlaces(candidates, q, 20).map(placeDto);
    },
  },
  {
    method: "GET",
    path: "/api/v1/places/:id",
    handler: ({ params }) => {
      const place = placeOr404(params.id);
      const saved = mySaved().find((s) => s.placeId === place.id) ?? null;
      const sourcePost =
        (saved?.source.refId && db.posts.find((p) => p.id === saved.source.refId)) ||
        db.posts.find((p) => p.visibility === "PUBLIC" && p.photos.some((ph) => ph.placeId === place.id));
      const author = sourcePost ? findUser(sourcePost.authorId) : null;
      const visits = db.plans
        .filter((p) => p.ownerId === ME_ID && p.items.some((i) => i.placeId === place.id && i.visited))
        .map((p) => ({ planId: p.id, title: p.title, date: p.date }));
      return {
        place: placeDto(place),
        weeklyHours: weeklyHours(place.businessHours ?? null),
        hoursExceptions: [],
        hasPersonalRecords: true,
        saved: saved ? savedPlaceDto(saved) : null,
        discoveredFrom:
          sourcePost && author
            ? {
                postId: sourcePost.id,
                authorUsername: author.username,
                quote: sourcePost.content.split("\n")[0],
                imageUrl: sourcePost.photos.find((ph) => ph.placeId === place.id)?.url ?? null,
              }
            : null,
        relatedPostCount: db.posts.filter((p) => p.photos.some((ph) => ph.placeId === place.id)).length,
        visits,
        isOwner: place.isCustom && place.ownerId === ME_ID,
      };
    },
  },
  {
    /**
     * 내 장소 만들기 (#312, 백엔드 MyPlaceController와 같은 계약). 지도에서 지정한 위치에 내 장소를 만들고 내 지도에 저장합니다.
     * 내 장소는 항상 비공개이고(visibility · imageUrl은 받지 않음), 응답은 PlaceDto + savedPlaceId입니다.
     */
    method: "POST",
    path: "/api/v1/places",
    delay: 400,
    handler: ({ body }) => {
      const name = String(body?.name ?? "").trim();
      if (!name) throw new HttpError(400, "SUBMISSION_NAME_REQUIRED", "장소 이름을 입력해 주세요.");
      if ([...name].length > 40) throw new HttpError(400, "NAME_TOO_LONG", "장소 이름은 40자까지 쓸 수 있어요.");
      const category = typeof body?.category === "string" ? body.category.trim() : "";
      if (!category) throw new HttpError(400, "CATEGORY_REQUIRED", "카테고리를 선택해 주세요.");
      if (!PLACE_CATEGORIES.some((value) => value === category)) throw new HttpError(400, "INVALID_CATEGORY", "카테고리를 다시 선택해 주세요.");
      const description = String(body?.description ?? "").trim();
      if ([...description].length > 200) throw new HttpError(400, "DESCRIPTION_TOO_LONG", "설명은 200자까지 쓸 수 있어요.");
      const { lat, lng } = body ?? {};
      if (typeof lat !== "number" || typeof lng !== "number" || !Number.isFinite(lat) || !Number.isFinite(lng)
          || lat < -90 || lat > 90 || lng < -180 || lng > 180) {
        throw new HttpError(400, "INVALID_COORDINATES", "위치를 지정해 주세요.");
      }
      const nearest = [...db.places]
        .filter((p) => !p.isCustom)
        .sort((a, b) => distanceMeters(a, body) - distanceMeters(b, body))[0];
      const place = {
        id: randomUUID(),
        name,
        address: `${nearest?.region ?? "선택한 위치"} 부근 · 직접 지정한 좌표`,
        region: nearest?.region ?? "",
        lat: body.lat,
        lng: body.lng,
        category,
        isCustom: true,
        ownerId: ME_ID,
        // 내 장소는 항상 비공개 (공개 지도에 올리는 길은 제보)
        visibility: "PRIVATE" as const,
        description,
        imageUrl: null,
        businessHours: null,
      };
      db.places.push(place);
      const saved: SavedPlaceRow = {
        id: nextId("sp"),
        ownerId: ME_ID,
        placeId: place.id,
        collectionIds: [],
        visitStatus: "WANT_TO_GO",
        memo: "",
        savedAt: new Date().toISOString(),
        source: { type: "CUSTOM", refId: null, label: "직접 등록한 장소" },
      };
      db.savedPlaces.push(saved);
      return json201({ ...placeDto(place), savedPlaceId: saved.id });
    },
  },

  // ── 저장한 장소 (내 지도) ──────────────────────────────
  {
    method: "GET",
    path: "/api/v1/saved-places",
    delay: 250,
    handler: (ctx) => {
      const userId = currentUserId(ctx);
      return mySaved(userId ?? ME_ID)
        .filter((saved) => findPlace(saved.placeId))
        .sort((a, b) => b.savedAt.localeCompare(a.savedAt))
        .map((saved) => ({ ...savedPlaceDto(saved), canSubmitPlace: canSubmitPlace(findPlace(saved.placeId), userId) }));
    },
  },
  {
    /**
     * 장소 찜콩. 같은 장소는 한 번만 저장하고(중복 제거),
     * 이미 저장된 장소는 새로 만들지 않고 선택한 컬렉션에만 연결합니다.
     */
    method: "POST",
    path: "/api/v1/saved-places",
    delay: 400,
    handler: ({ body }) => {
      const placeIds: string[] = [...new Set<string>(body?.placeIds ?? [])];
      const collectionIds: string[] = body?.collectionIds ?? [];
      if (placeIds.length === 0) throw new HttpError(400, "NO_PLACE", "저장할 장소를 선택해 주세요.");
      assertMyCollections(collectionIds);

      const created: string[] = [];
      const linked: string[] = [];
      for (const placeId of placeIds) {
        placeOr404(placeId);
        const existing = mySaved().find((s) => s.placeId === placeId);
        if (existing) {
          existing.collectionIds = [...new Set([...existing.collectionIds, ...collectionIds])];
          linked.push(placeId);
        } else {
          const row: SavedPlaceRow = {
            id: nextId("sp"),
            ownerId: ME_ID,
            placeId,
            collectionIds: [...collectionIds],
            visitStatus: "WANT_TO_GO",
            memo: "",
            savedAt: new Date().toISOString(),
            source: body?.source ?? { type: "SEARCH", refId: null, label: "직접 저장" },
          };
          db.savedPlaces.push(row);
          created.push(placeId);
        }
      }
      return { createdPlaceIds: created, linkedPlaceIds: linked };
    },
  },
  {
    method: "PATCH",
    path: "/api/v1/saved-places",
    handler: ({ body }) => {
      const ids: string[] = body?.ids ?? [];
      const targets = mySaved().filter((s) => ids.includes(s.id));
      assertMyCollections([...(body?.addCollectionIds ?? []), ...(body?.setCollectionIds ?? [])]);
      for (const s of targets) {
        if (body.visitStatus) s.visitStatus = body.visitStatus;
        if (typeof body.memo === "string") s.memo = body.memo;
        if (body.setCollectionIds) s.collectionIds = [...body.setCollectionIds];
        if (body.addCollectionIds) s.collectionIds = [...new Set([...s.collectionIds, ...body.addCollectionIds])];
        if (body.removeCollectionIds) {
          s.collectionIds = s.collectionIds.filter((c) => !body.removeCollectionIds.includes(c));
        }
      }
      return targets.map(savedPlaceDto);
    },
  },
  {
    method: "DELETE",
    path: "/api/v1/saved-places",
    handler: ({ body }) => {
      const ids: string[] = body?.ids ?? [];
      // 백엔드처럼 사진 연결만 함께 사라지고 사진 기록은 남습니다 (정리 스케줄러 #307)
      db.savedPlaces = db.savedPlaces.filter((s) => !(s.ownerId === ME_ID && ids.includes(s.id)));
      return undefined;
    },
  },

  // ── 저장 장소 사진 (#292 · #293, 백엔드와 같은 계약 · 오류 코드) ─────────
  {
    /** 내 저장 장소에 사진 붙이기. 지금은 장소당 1장 */
    method: "POST",
    path: "/api/v1/saved-places/:id/photos",
    delay: 300,
    handler: ({ params, body }) => {
      const saved = mySaved().find((s) => s.id === params.id);
      if (!saved) throw new HttpError(404, "SAVED_PLACE_NOT_FOUND", "저장한 장소를 찾을 수 없어요.");
      const mediaId = body?.mediaId;
      if (typeof mediaId !== "number" || !Number.isInteger(mediaId) || mediaId <= 0) {
        throw new HttpError(400, "INVALID_INPUT", "사진을 선택해 주세요.");
      }
      const url = ensureSavedPlacePhoto(ME_ID, mediaId);
      if (saved.photo) {
        throw new HttpError(409, "SAVED_PLACE_PHOTO_LIMIT", "사진은 한 장만 올릴 수 있어요.");
      }
      if (db.savedPlaces.some((s) => s.photo?.mediaId === mediaId)) {
        throw new HttpError(409, "PHOTO_ALREADY_ATTACHED", "이미 등록된 사진이에요.");
      }
      saved.photo = { id: nextId("sph"), mediaId, url, createdAt: new Date().toISOString() };
      return json201({ id: saved.photo.id, url: saved.photo.url, createdAt: saved.photo.createdAt });
    },
  },
  {
    /** 내 저장 장소의 사진 지우기. 사진 기록 · 저장소 파일까지 지웁니다 */
    method: "DELETE",
    path: "/api/v1/saved-places/:id/photos/:photoId",
    handler: ({ params }) => {
      const saved = mySaved().find((s) => s.id === params.id);
      if (!saved) throw new HttpError(404, "SAVED_PLACE_NOT_FOUND", "저장한 장소를 찾을 수 없어요.");
      if (!saved.photo || saved.photo.id !== params.photoId) {
        throw new HttpError(404, "SAVED_PLACE_PHOTO_NOT_FOUND", "사진을 찾을 수 없어요.");
      }
      const { mediaId } = saved.photo;
      saved.photo = null;
      deleteSavedPlaceMedia(mediaId);
      return undefined;
    },
  },

  {
    /** 내 저장 장소의 사진 바꾸기. 백엔드처럼 확인이 모두 끝난 뒤에만 바꾸므로 실패하면 기존 사진이 그대로 남습니다 */
    method: "PUT",
    path: "/api/v1/saved-places/:id/photos/:photoId",
    delay: 300,
    handler: ({ params, body }) => {
      const saved = mySaved().find((s) => s.id === params.id);
      if (!saved) throw new HttpError(404, "SAVED_PLACE_NOT_FOUND", "저장한 장소를 찾을 수 없어요.");
      if (!saved.photo || saved.photo.id !== params.photoId) {
        throw new HttpError(404, "SAVED_PLACE_PHOTO_NOT_FOUND", "사진을 찾을 수 없어요.");
      }
      const mediaId = body?.mediaId;
      if (typeof mediaId !== "number" || !Number.isInteger(mediaId) || mediaId <= 0) {
        throw new HttpError(400, "INVALID_INPUT", "사진을 선택해 주세요.");
      }
      const url = ensureSavedPlacePhoto(ME_ID, mediaId);
      if (db.savedPlaces.some((s) => s.photo?.mediaId === mediaId)) {
        throw new HttpError(409, "PHOTO_ALREADY_ATTACHED", "이미 등록된 사진이에요.");
      }
      const oldMediaId = saved.photo.mediaId;
      saved.photo = { id: saved.photo.id, mediaId, url, createdAt: new Date().toISOString() };
      deleteSavedPlaceMedia(oldMediaId);
      return { id: saved.photo.id, url: saved.photo.url, createdAt: saved.photo.createdAt };
    },
  },

  // ── 컬렉션 ──────────────────────────────────────────
  {
    /** 내 컬렉션: 백엔드처럼 공개 범위와 관계없이 최신순 */
    method: "GET",
    path: "/api/v1/collections",
    handler: () => newestFirst(db.collections.filter((c) => c.ownerId === ME_ID)).map(collectionDto),
  },
  {
    /**
     * 컬렉션 만들기: 백엔드 POST /collections와 같은 검증 · 오류 코드 · 기본값(ERD), 201.
     * 다른 점 하나: 백엔드는 크리에이터 판매 자격 확인이 생기기 전까지 price를 400 PAID_COLLECTION_NOT_SUPPORTED로
     * 거절하지만, mock은 유료 컬렉션 화면을 만들 수 있게 크리에이터 규칙(parsePrice)을 그대로 둡니다.
     */
    method: "POST",
    path: "/api/v1/collections",
    handler: ({ body }) => {
      const title = String(body?.title ?? "").trim();
      if (!title) throw new HttpError(400, "NO_TITLE", "컬렉션 이름을 입력해 주세요.");
      if ([...title].length > COLLECTION_TITLE_MAX) {
        throw new HttpError(400, "TITLE_TOO_LONG", "컬렉션 이름은 30자까지 쓸 수 있어요.");
      }
      const description = String(body.description ?? "").trim();
      if ([...description].length > COLLECTION_DESCRIPTION_MAX) {
        throw new HttpError(400, "DESCRIPTION_TOO_LONG", "설명은 200자까지 쓸 수 있어요.");
      }
      const visibility = body.visibility ?? "PRIVATE";
      if (!VISIBILITIES.includes(visibility)) throw new HttpError(400, "INVALID_VISIBILITY", "공개 범위를 확인해 주세요.");
      const pinColor = body.pinColor ?? "GREEN";
      if (!PIN_COLORS.includes(pinColor)) throw new HttpError(400, "INVALID_PIN_COLOR", "핀 색을 확인해 주세요.");
      const row: CollectionRow = {
        id: nextId("c"),
        ownerId: ME_ID,
        title,
        description,
        coverImageUrl: null,
        visibility,
        pinColor,
        createdAt: new Date().toISOString(),
        price: parsePrice(body.price, visibility),
      };
      db.collections.push(row);
      return new RawResponse(201, { "Content-Type": "application/json; charset=utf-8" }, JSON.stringify(collectionDto(row)));
    },
  },
  {
    method: "GET",
    path: "/api/v1/collections/:id",
    handler: ({ params }) => {
      const c = collectionOr404(params.id);
      const mine = new Set(mySaved().map((s) => s.placeId));
      const ids = collectionPlaceIds(c);
      // 잠긴 유료 컬렉션은 앞의 몇 곳만 미리보기로 보내고, 나머지는 개수만 알려 줍니다.
      const visible = isLockedCollection(c) ? ids.slice(0, PREVIEW_COUNT) : ids;
      return {
        ...collectionDto(c),
        places: visible.map((id) => ({ ...placeDto(findPlace(id)!), savedByMe: mine.has(id) })),
        lockedPlaceCount: ids.length - visible.length,
      };
    },
  },
  {
    /** 컬렉션 수정: 백엔드처럼 PUT(여러 항목을 함께 바꿈), 보내지 않은 항목은 그대로 둡니다. */
    method: "PUT",
    path: "/api/v1/collections/:id",
    handler: ({ params, body }) => {
      const c = myCollectionOr404(params.id);
      if (typeof body?.title === "string" && body.title.trim()) c.title = body.title.trim();
      if (typeof body?.description === "string") c.description = body.description;
      if (body?.visibility) c.visibility = body.visibility;
      if (body?.pinColor) c.pinColor = body.pinColor;
      if (typeof body?.pinIcon === "string") c.pinIcon = body.pinIcon.trim() || null;
      if (typeof body?.isListed === "boolean") c.isListed = body.isListed;
      // 가격: 보내면 다시 검사하고, 공개 범위를 전체 공개가 아니게 바꾸면 무료로 돌립니다.
      if (body?.price !== undefined) c.price = parsePrice(body.price, c.visibility);
      else if (c.price && c.visibility !== "PUBLIC") c.price = null;
      // 컬렉션에서 빼기: 저장한 장소 자체는 지우지 않습니다.
      const remove: string[] = body?.removePlaceIds ?? [];
      for (const s of mySaved()) {
        if (remove.includes(s.placeId)) s.collectionIds = s.collectionIds.filter((id) => id !== c.id);
      }
      return collectionDto(c);
    },
  },
  {
    /**
     * 컬렉션에 장소 담기 (#287): 백엔드 POST /collections/{id}/items와 같은 검증 · 오류 코드, 200 CollectionDto.
     * 내 지도에 저장한 장소만 담고, 하나라도 아니면 아무것도 담지 않습니다. 이미 담긴 장소는 건너뛰고,
     * 새 장소는 보낸 순서대로 맨 뒤에 붙습니다. 오류 순서도 백엔드와 같습니다(입력 → 컬렉션 → 저장 여부).
     */
    method: "POST",
    path: "/api/v1/collections/:id/items",
    handler: ({ params, body }) => {
      const placeIds = distinctStrings(body?.placeIds);
      if (placeIds.length === 0) throw new HttpError(400, "NO_PLACE_SELECTED", "담을 장소를 선택해 주세요.");
      if (placeIds.length > MAX_PLACES_PER_ADD) {
        throw new HttpError(400, "TOO_MANY_PLACES", `한 번에 ${MAX_PLACES_PER_ADD}곳까지 담을 수 있어요.`);
      }
      const c = myCollectionOr404(params.id);
      const saved = new Map(mySaved().map((s) => [s.placeId, s]));
      if (!placeIds.every((id) => saved.has(id))) {
        throw new HttpError(400, "PLACE_NOT_SAVED", "내 지도에 저장한 장소만 담을 수 있어요.");
      }
      const order = collectionPlaceIds(c);
      for (const id of placeIds) {
        const s = saved.get(id)!;
        if (s.collectionIds.includes(c.id)) continue;
        s.collectionIds = [...s.collectionIds, c.id];
        order.push(id);
      }
      c.placeOrder = order;
      return collectionDto(c);
    },
  },
  {
    /**
     * 컬렉션 장소 순서 바꾸기 (#289): 백엔드 PUT /collections/{id}/items/reorder와 같은 규칙, 200 CollectionDto.
     * 보낸 장소를 보낸 순서대로 앞에, 보내지 않은 장소는 기존 순서대로 뒤에 둡니다.
     * 컬렉션에 없는 장소 · 중복은 건너뜁니다.
     */
    method: "PUT",
    path: "/api/v1/collections/:id/items/reorder",
    handler: ({ params, body }) => {
      const placeIds = distinctStrings(body?.placeIds);
      if (placeIds.length === 0) throw new HttpError(400, "NO_PLACE_SELECTED", "순서를 바꿀 장소를 선택해 주세요.");
      const c = myCollectionOr404(params.id);
      const current = collectionPlaceIds(c);
      const front = placeIds.filter((id) => current.includes(id));
      c.placeOrder = [...front, ...current.filter((id) => !front.includes(id))];
      return collectionDto(c);
    },
  },
  {
    /**
     * 유료 컬렉션 구매 (단건). 지금은 테스트 결제만 받습니다.
     * PG 연결 후에는 결제창 승인 결과(paymentKey 등)를 받아 서버에서 결제 승인 API로 확인한 뒤 기록합니다.
     */
    method: "POST",
    path: "/api/v1/collections/:id/purchase",
    delay: 700,
    handler: ({ params, body }) => {
      const c = collectionOr404(params.id);
      if (!c.price) throw new HttpError(400, "NOT_FOR_SALE", "판매 중인 컬렉션이 아니에요.");
      if (c.ownerId === ME_ID) throw new HttpError(400, "OWN_COLLECTION", "내 컬렉션은 구매할 수 없어요.");
      if (hasPurchased(c.id)) throw new HttpError(409, "ALREADY_PURCHASED", "이미 구매한 컬렉션이에요.");
      if (body?.method !== "TEST") throw new HttpError(400, "BAD_METHOD", "지금은 테스트 결제만 가능해요.");
      if (Number(body?.amount) !== c.price) throw new HttpError(409, "PRICE_CHANGED", "가격이 바뀌었어요. 다시 확인해 주세요.");
      db.purchases.push({ id: nextId("pur"), userId: ME_ID, collectionId: c.id, amount: c.price, method: "TEST", purchasedAt: new Date().toISOString() });
      const mine = new Set(mySaved().map((s) => s.placeId));
      return {
        ...collectionDto(c),
        places: collectionPlaceIds(c).map((id) => ({ ...placeDto(findPlace(id)!), savedByMe: mine.has(id) })),
        lockedPlaceCount: 0,
      };
    },
  },
  {
    /** 컬렉션 삭제는 저장한 장소를 지우지 않고 연결만 끊습니다. */
    method: "DELETE",
    path: "/api/v1/collections/:id",
    handler: ({ params }) => {
      const c = myCollectionOr404(params.id);
      db.collections = db.collections.filter((col) => col.id !== c.id);
      for (const s of mySaved()) s.collectionIds = s.collectionIds.filter((id) => id !== c.id);
      return undefined;
    },
  },
];
