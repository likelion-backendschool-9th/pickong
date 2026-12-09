import { db, findPlace, ME_ID, nextId, planDto } from "../db.ts";
import type { PlanItemRow, PlanRow } from "../fixtures/types.ts";
import { routeLegs, suggestRoute } from "../lib/routeSuggestion.ts";
import { HttpError, type Route } from "../router.ts";

/**
 * 일정 (#342). 백엔드 plan 모듈과 같은 규칙 · 오류 코드입니다(common_blueprint 5.19).
 * 일정은 본인만 볼 수 있어 남의 일정은 404 PLAN_NOT_FOUND입니다.
 */

const MAX_TITLE = 40;
const MAX_REGION = 30;
const MAX_MEMO = 100;
const MAX_ITEMS = 30;

const fail = (status: number, code: string, message: string): never => {
  throw new HttpError(status, code, message);
};

const planOr404 = (id: string) =>
  db.plans.find((p) => p.id === id && p.ownerId === ME_ID) ?? fail(404, "PLAN_NOT_FOUND", "일정을 찾을 수 없어요.");

const ensureNotDone = (plan: PlanRow) => {
  if (plan.status === "DONE") fail(409, "PLAN_DONE", "다녀온 일정은 방문 기록에서 고칠 수 있어요.");
};

const TIME_RE = /^([01]\d|2[0-3]):[0-5]\d$/;
const DATE_RE = /^\d{4}-\d{2}-\d{2}$/;

function title(raw: unknown): string {
  const value = typeof raw === "string" ? raw.trim() : "";
  if (!value) fail(400, "PLAN_TITLE_REQUIRED", "일정 제목을 입력해 주세요.");
  if (value.length > MAX_TITLE) fail(400, "PLAN_TITLE_TOO_LONG", "일정 제목은 40자까지 쓸 수 있어요.");
  return value;
}

function optional(raw: unknown, max: number, code: string, message: string): string {
  const value = typeof raw === "string" ? raw.trim() : "";
  if (value.length > max) fail(400, code, message);
  return value;
}

/** 고정 시간은 HH:mm 또는 null */
function parseFixedTime(raw: unknown): string | null {
  if (raw === null || raw === undefined || raw === "") return null;
  if (typeof raw !== "string" || !TIME_RE.test(raw)) fail(400, "INVALID_FIXED_TIME", "고정 시간 형식이 올바르지 않아요.");
  return raw as string;
}

function placeOr404(placeId: unknown): string {
  if (typeof placeId !== "string" || !placeId) fail(400, "PLAN_PLACE_REQUIRED", "일정에 넣을 장소를 골라 주세요.");
  if (!findPlace(placeId as string)) fail(404, "PLACE_NOT_FOUND", "장소를 찾을 수 없어요.");
  return placeId as string;
}

/**
 * 장소 목록 전체. 같은 id · 같은 장소인 항목은 그대로 두고(방문 여부 유지) 순서 · 고정 시간만 바꿉니다.
 * 화면이 보낸 visited는 쓰지 않습니다. 다녀온 곳은 방문 기록으로만 바뀝니다.
 */
function parseItems(raw: unknown, previous: PlanItemRow[] = []): PlanItemRow[] {
  if (!Array.isArray(raw)) fail(400, "INVALID_INPUT", "입력값을 확인해 주세요.");
  const list = raw as { id?: unknown; placeId?: unknown; fixedTime?: unknown }[];
  if (list.length > MAX_ITEMS) fail(400, "TOO_MANY_PLAN_ITEMS", "일정에는 장소를 30곳까지 넣을 수 있어요.");
  const items = list.map((it) => {
    const placeId = placeOr404(it?.placeId);
    const before = previous.find((p) => p.id === it?.id && p.placeId === placeId);
    return {
      id: before ? before.id : nextId("pi"),
      placeId,
      fixedTime: parseFixedTime(it?.fixedTime),
      visited: before ? before.visited : false,
    };
  });
  if (new Set(items.map((i) => i.placeId)).size !== items.length) {
    fail(400, "DUPLICATE_PLAN_PLACE", "같은 장소는 일정에 한 번만 넣을 수 있어요.");
  }
  return items;
}

/** 내 지도에 저장된 장소만 ‘방문 완료’로 바꿉니다. 저장하지 않은 곳은 저장하지 않습니다(화면이 먼저 묻고 저장). */
function markVisited(placeId: string) {
  const saved = db.savedPlaces.find((s) => s.ownerId === ME_ID && s.placeId === placeId);
  if (saved) saved.visitStatus = "VISITED";
}

export const planRoutes: Route[] = [
  {
    method: "GET",
    path: "/api/v1/plans",
    delay: 250,
    handler: () =>
      db.plans
        .filter((p) => p.ownerId === ME_ID)
        .sort((a, b) => a.date.localeCompare(b.date))
        .map(planDto),
  },
  {
    /** 새 일정은 ‘계획 중’으로 시작합니다. */
    method: "POST",
    path: "/api/v1/plans",
    delay: 400,
    handler: ({ body }) => {
      const date = typeof body?.date === "string" ? body.date.trim() : "";
      if (!DATE_RE.test(date)) fail(400, "INVALID_PLAN_DATE", "일정 날짜를 확인해 주세요.");
      const plan: PlanRow = {
        id: nextId("plan"),
        ownerId: ME_ID,
        title: title(body?.title),
        date,
        region: optional(body?.region, MAX_REGION, "PLAN_REGION_TOO_LONG", "지역은 30자까지 쓸 수 있어요."),
        memo: optional(body?.memo, MAX_MEMO, "PLAN_MEMO_TOO_LONG", "동행자 · 메모는 100자까지 쓸 수 있어요."),
        status: "PLANNING",
        items: parseItems(body?.items ?? []),
      };
      db.plans.push(plan);
      return planDto(plan);
    },
  },
  { method: "GET", path: "/api/v1/plans/:id", handler: ({ params }) => planDto(planOr404(params.id)) },
  {
    /** 동선 추천 (#395): 1번에서 출발해 이동이 가장 짧은 순서. DB를 바꾸지 않습니다 */
    method: "GET",
    path: "/api/v1/plans/:id/route-suggestion",
    delay: 300,
    handler: ({ params }) =>
      suggestRoute(
        planDto(planOr404(params.id)).items.map((item) => ({
          id: item.id,
          lat: item.place.lat,
          lng: item.place.lng,
          fixedTime: item.fixedTime,
        })),
      ),
  },
  {
    /**
     * 동선 구간 (#405): itemIds(쉼표로 구분) 순서대로 이어지는 구간. mock은 모두 직선 어림입니다.
     * 일정의 항목을 빠짐없이 한 번씩 보내야 하고, 아니면 400 PLAN_ITEM_NOT_FOUND
     */
    method: "GET",
    path: "/api/v1/plans/:id/route-legs",
    delay: 200,
    handler: ({ params, query }) => {
      const items = planDto(planOr404(params.id)).items;
      const ids = (query.get("itemIds") ?? "").split(",").filter(Boolean);
      const byId = new Map(items.map((item) => [item.id, item]));
      if (ids.length !== items.length || new Set(ids).size !== ids.length || ids.some((id) => !byId.has(id))) {
        fail(400, "PLAN_ITEM_NOT_FOUND", "일정에 없는 장소예요. 새로고침한 뒤 다시 시도해 주세요.");
      }
      return routeLegs(
        ids.map((id) => {
          const item = byId.get(id)!;
          return { id, lat: item.place.lat, lng: item.place.lng, fixedTime: item.fixedTime };
        }),
      );
    },
  },
  {
    /**
     * 제목 · 날짜(#495) · 장소 목록 저장 · 계획 완료(status: UPCOMING) · 다시 수정(status: PLANNING). 보내지 않은 항목은 그대로.
     * 다녀온 일정은 날짜도 바꿀 수 없습니다. 날짜를 옮기면 백엔드는 일정 알림을 새 날짜에 다시 보내지만, mock은 일정 알림을 만들지 않으므로 할 일이 없습니다.
     */
    method: "PUT",
    path: "/api/v1/plans/:id",
    handler: ({ params, body }) => {
      const plan = planOr404(params.id);
      const status = body?.status;
      if (status != null && status !== "PLANNING" && status !== "UPCOMING") {
        fail(400, "INVALID_PLAN_STATUS", "일정 상태를 확인해 주세요.");
      }
      const nextTitle = body?.title != null ? title(body.title) : plan.title;
      let date = plan.date;
      if (body?.date != null) {
        date = typeof body.date === "string" ? body.date.trim() : "";
        if (!DATE_RE.test(date)) fail(400, "INVALID_PLAN_DATE", "일정 날짜를 확인해 주세요.");
        ensureNotDone(plan);
      }
      let items = plan.items;
      if (body?.items != null) {
        ensureNotDone(plan);
        items = parseItems(body.items, plan.items);
      }
      if (status != null) {
        ensureNotDone(plan);
        if (status === "UPCOMING" && items.length === 0) fail(400, "EMPTY_PLAN", "일정에 장소를 1곳 이상 넣어 주세요.");
      }
      plan.title = nextTitle;
      plan.date = date;
      plan.items = items;
      if (status != null) plan.status = status;
      return planDto(plan);
    },
  },
  {
    method: "DELETE",
    path: "/api/v1/plans/:id",
    handler: ({ params }) => {
      planOr404(params.id);
      db.plans = db.plans.filter((p) => p.id !== params.id);
      return undefined;
    },
  },
  {
    /**
     * 방문 기록. 처음 기록할 때와 다녀온 일정을 고칠 때 모두 씁니다.
     * 기록한 뒤의 장소 목록(items: [{ id, placeId, visited }])을 순서대로 받습니다.
     * id가 있는 줄은 그 항목을 남기고 다녀왔는지를 바꾸며(false면 ‘안 간 곳’), 목록에 없는 기존 항목은 빠집니다.
     * id가 없는 줄은 일정에 없었지만 들른 곳이고 다녀온 곳으로 넣습니다.
     * 처음 다녀온 곳이 된 장소는 내 지도에 저장돼 있으면 ‘방문 완료’가 됩니다.
     */
    method: "POST",
    path: "/api/v1/plans/:id/visits",
    handler: ({ params, body }) => {
      const plan = planOr404(params.id);
      const rows = (Array.isArray(body?.items) ? body.items : []) as { id?: unknown; placeId?: unknown; visited?: unknown }[];
      if (rows.length === 0) fail(400, "EMPTY_PLAN", "일정에 장소를 1곳 이상 넣어 주세요.");
      if (rows.length > MAX_ITEMS) fail(400, "TOO_MANY_PLAN_ITEMS", "일정에는 장소를 30곳까지 넣을 수 있어요.");
      const placeIds = rows.map((r) => placeOr404(r?.placeId));
      if (new Set(placeIds).size !== placeIds.length) fail(400, "DUPLICATE_PLAN_PLACE", "같은 장소는 일정에 한 번만 넣을 수 있어요.");

      const usedIds = new Set<string>();
      const newly: string[] = [];
      const next = rows.map((row, i) => {
        const placeId = placeIds[i];
        if (row?.id == null || row.id === "") {
          newly.push(placeId);
          return { id: nextId("pi"), placeId, fixedTime: null, visited: true };
        }
        const before = plan.items.find((it) => it.id === String(row.id));
        if (!before || before.placeId !== placeId || usedIds.has(before.id)) {
          fail(400, "PLAN_ITEM_NOT_FOUND", "일정에 없는 장소예요. 새로고침한 뒤 다시 시도해 주세요.");
        }
        usedIds.add(before!.id);
        const visited = row.visited === true;
        if (visited && !before!.visited) newly.push(placeId);
        return { ...before!, visited };
      });

      plan.items = next;
      plan.status = "DONE";
      newly.forEach(markVisited);
      return planDto(plan);
    },
  },
];
