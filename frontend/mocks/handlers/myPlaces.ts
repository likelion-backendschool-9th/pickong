import { ALLEY_PLACE_ID } from "../fixtures/places.ts";
import { db, findPlace, ME_ID, placeDto, savedPlaceDto } from "../db.ts";
import { PLACE_CATEGORIES } from "../lib/placeCategories.ts";
import { HttpError, notFound, type Route } from "../router.ts";

/* 개인 태그 · 직접 등록 장소 관리 (mock 메모리 상태). 장소별 개인 사진은 handlers/places.ts의 저장 장소 사진 */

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
    /**
     * 직접 등록한 장소 수정 (#507, 백엔드와 같은 계약). 보낸 값만 등록(POST /places)과 같은 규칙 · 오류 코드로 검사해 바꿉니다.
     * 설명은 빈 문자열이면 지웁니다. 공개 범위는 받지 않습니다(내 장소는 항상 비공개, #312).
     */
    method: "PATCH",
    path: "/api/v1/places/:id",
    delay: 300,
    handler: ({ params, body }) => {
      const place = myCustomPlaceOr404(params.id);
      // 모두 검사한 뒤에 바꿔서, 오류가 나면 아무것도 바뀌지 않습니다(백엔드 트랜잭션과 같음)
      const next = { name: place.name, category: place.category, description: place.description };
      if (body?.name != null) {
        const name = String(body.name).trim();
        if (!name) throw new HttpError(400, "SUBMISSION_NAME_REQUIRED", "장소 이름을 입력해 주세요.");
        if ([...name].length > 40) throw new HttpError(400, "NAME_TOO_LONG", "장소 이름은 40자까지 쓸 수 있어요.");
        next.name = name;
      }
      if (body?.category != null) {
        const category = String(body.category).trim();
        if (!category) throw new HttpError(400, "CATEGORY_REQUIRED", "카테고리를 선택해 주세요.");
        const known = PLACE_CATEGORIES.find((value) => value === category);
        if (!known) throw new HttpError(400, "INVALID_CATEGORY", "카테고리를 다시 선택해 주세요.");
        next.category = known;
      }
      if (body?.description != null) {
        const description = String(body.description).trim();
        if ([...description].length > 200) throw new HttpError(400, "DESCRIPTION_TOO_LONG", "설명은 200자까지 쓸 수 있어요.");
        next.description = description;
      }
      Object.assign(place, next);
      // mock은 설명이 없으면 ""로 저장하지만, 백엔드는 설명을 지우면 null을 줍니다
      return { ...placeDto(place), description: place.description || null };
    },
  },
  {
    /**
     * 직접 등록한 장소 삭제 (#508, 백엔드와 같은 결과). 204
     * - 내 지도 저장(저장 장소 사진 포함) · 컬렉션 구성 · 태그가 함께 지워집니다.
     * - 이 장소를 올린 게시물은 남고 사진 · 텍스트 항목의 장소만 비워집니다.
     * - 일정에서는 이 장소가 빠지고 남은 순서가 그대로 당겨집니다(다녀온 일정도 같음).
     * - 남이 가져가 만든 복제본(#509)은 그 회원의 장소라 남습니다.
     * 백엔드는 장소를 소프트 삭제하지만, mock은 행을 지워도 보이는 결과가 같아 행을 지웁니다.
     */
    method: "DELETE",
    path: "/api/v1/places/:id",
    handler: ({ params }) => {
      const place = myCustomPlaceOr404(params.id);
      db.places = db.places.filter((p) => p.id !== place.id);
      db.savedPlaces = db.savedPlaces.filter((s) => s.placeId !== place.id);
      for (const collection of db.collections) {
        if (collection.placeOrder) collection.placeOrder = collection.placeOrder.filter((id) => id !== place.id);
      }
      for (const post of db.posts) {
        for (const photo of post.photos) if (photo.placeId === place.id) photo.placeId = null;
        for (const item of post.items ?? []) if (item.placeId === place.id) item.placeId = null;
      }
      for (const plan of db.plans) plan.items = plan.items.filter((item) => item.placeId !== place.id);
      delete tagsByPlace[place.id];
      return undefined;
    },
  },
];
