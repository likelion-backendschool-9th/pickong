import { ALLEY_PLACE_ID } from "../fixtures/places.ts";
import { db, findPlace, ME_ID, placeDto, savedPlaceDto } from "../db.ts";
import { HttpError, notFound, type Route } from "../router.ts";

/* 개인 태그 · 직접 등록 장소 관리 (mock 메모리 상태). 장소별 개인 사진은 handlers/places.ts의 저장 장소 사진 */

const CATEGORIES = ["CAFE", "RESTAURANT", "PHOTO_SPOT", "SHOP", "EXHIBITION", "STREET", "PARK", "ATTRACTION", "STATION", "ETC"];

const mySaved = () => db.savedPlaces.filter((s) => s.ownerId === ME_ID);
const mySavedOr400 = (placeId: string) => {
  const saved = mySaved().find((s) => s.placeId === placeId);
  if (!saved) throw new HttpError(400, "NOT_SAVED", "찜콩한 장소에만 사진과 태그를 남길 수 있어요.");
  return saved;
};
const myCustomPlaceOr404 = (id: string) => {
  const place = findPlace(id);
  if (!place || !place.isCustom || place.ownerId !== ME_ID) return notFound("직접 등록한 장소");
  return place;
};

/** 저장한 장소별 개인 태그 (placeId → 태그). 나만 보는 분류입니다. */
const tagsByPlace: Record<string, string[]> = {
  "p-onyu": ["조용한", "작업하기좋은", "디저트"],
  "p-salt": ["디저트", "포장"],
  "p-gyeol": ["전시", "비오는날"],
  "p-yeonmu": ["산책", "사진"],
  "p-hanok": ["사진", "산책", "외국인친구"],
  "p-book": ["조용한", "비오는날"],
  "p-baram": ["작업하기좋은"],
  [ALLEY_PLACE_ID]: ["사진", "노을"],
  "p-my-bench": ["노을", "산책"],
};

const normTag = (t: string) => t.replace(/^#/, "").replace(/\s+/g, "").trim();

function tagSummary() {
  const saved = new Set(mySaved().map((s) => s.placeId));
  const counts = new Map<string, number>();
  for (const [placeId, tags] of Object.entries(tagsByPlace)) {
    if (!saved.has(placeId)) continue;
    for (const t of tags) counts.set(t, (counts.get(t) ?? 0) + 1);
  }
  return [...counts].map(([name, placeCount]) => ({ name, placeCount }));
}

export const myPlaceRoutes: Route[] = [
  // ── 개인 태그 ──────────────────────────────────────
  {
    method: "GET",
    path: "/api/v1/me/tags",
    handler: ({ query }) => {
      const q = normTag(query.get("q") ?? "").toLowerCase();
      return tagSummary()
        .filter((t) => !q || t.name.toLowerCase().includes(q))
        .sort((a, b) => b.placeCount - a.placeCount || a.name.localeCompare(b.name));
    },
  },
  {
    method: "GET",
    path: "/api/v1/me/tags/:name/places",
    handler: ({ params }) => {
      const name = normTag(decodeURIComponent(params.name));
      const places = mySaved().filter((s) => tagsByPlace[s.placeId]?.includes(name));
      return { name, places: places.map((s) => ({ ...savedPlaceDto(s), tags: tagsByPlace[s.placeId] ?? [] })) };
    },
  },
  { method: "GET", path: "/api/v1/me/places/:id/tags", handler: ({ params }) => tagsByPlace[params.id] ?? [] },
  {
    method: "PUT",
    path: "/api/v1/me/places/:id/tags",
    handler: ({ params, body }) => {
      mySavedOr400(params.id);
      const list: unknown = body?.tags;
      if (!Array.isArray(list)) throw new HttpError(400, "INVALID_INPUT", "태그 형식을 확인해 주세요.");
      const tags = [...new Set(list.map((t) => normTag(String(t))).filter(Boolean))];
      if (tags.some((t) => t.length > 15)) throw new HttpError(400, "INVALID_INPUT", "태그는 15자까지 쓸 수 있어요.");
      if (tags.length > 10) throw new HttpError(400, "INVALID_INPUT", "태그는 장소마다 10개까지 달 수 있어요.");
      tagsByPlace[params.id] = tags;
      return tags;
    },
  },

  // 장소별 개인 사진은 저장 장소 사진(/saved-places/:id/photos, handlers/places.ts)으로 옮겼습니다 (#301)

  // ── 직접 등록 장소 관리 ─────────────────────────────
  {
    method: "GET",
    path: "/api/v1/me/places",
    // 백엔드(#506)처럼 최신순. mock 장소에는 만든 시각이 없어, 새 장소를 끝에 넣는 배열을 거꾸로 읽습니다.
    handler: () =>
      db.places
        .filter((p) => p.isCustom && p.ownerId === ME_ID)
        .reverse()
        .map(placeDto),
  },
  {
    method: "PATCH",
    path: "/api/v1/places/:id",
    delay: 300,
    handler: ({ params, body }) => {
      const place = myCustomPlaceOr404(params.id);
      if (body?.name !== undefined) {
        const name = String(body.name).trim();
        if (!name) throw new HttpError(400, "INVALID_INPUT", "장소 이름을 입력해 주세요.");
        if (name.length > 30) throw new HttpError(400, "INVALID_INPUT", "장소 이름은 30자까지 쓸 수 있어요.");
        place.name = name;
      }
      if (body?.category !== undefined) {
        if (!CATEGORIES.includes(body.category)) throw new HttpError(400, "INVALID_INPUT", "카테고리를 확인해 주세요.");
        place.category = body.category;
      }
      // 공개 범위는 바꾸지 않습니다: 내 장소는 항상 비공개이고, 게시물에 올리면 그 게시물의 공개 범위를 따릅니다 (#312)
      if (body?.description !== undefined) place.description = String(body.description).slice(0, 200);
      return placeDto(place);
    },
  },
  {
    /** 직접 등록한 장소 삭제: 내 지도 저장(과 저장 장소 사진 연결) · 태그도 함께 지웁니다. */
    method: "DELETE",
    path: "/api/v1/places/:id",
    handler: ({ params }) => {
      const place = myCustomPlaceOr404(params.id);
      db.places = db.places.filter((p) => p.id !== place.id);
      db.savedPlaces = db.savedPlaces.filter((s) => s.placeId !== place.id);
      delete tagsByPlace[place.id];
      return undefined;
    },
  },
];
