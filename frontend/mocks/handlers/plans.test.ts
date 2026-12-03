import { createServer, type Server } from "node:http";
import type { AddressInfo } from "node:net";
import { afterAll, beforeAll, describe, expect, it } from "vitest";
import { db, ME_ID } from "../db.ts";
import { createRouter } from "../router.ts";
import { planRoutes } from "./plans.ts";

/** 일정 mock (#342)이 백엔드 /plans와 같은 계약 · 오류 코드인지 확인합니다(common_blueprint 5.19). */
describe("일정 mock", () => {
  let server: Server;
  let base: string;

  beforeAll(async () => {
    const router = createRouter(planRoutes);
    server = createServer((req, res) => router(req, res));
    await new Promise<void>((resolve) => server.listen(0, "127.0.0.1", () => resolve()));
    base = `http://127.0.0.1:${(server.address() as AddressInfo).port}`;
  });

  afterAll(async () => {
    await new Promise<void>((resolve, reject) => server.close((error) => (error ? reject(error) : resolve())));
  });

  const call = async (method: string, path: string, body?: unknown) => {
    const response = await fetch(`${base}${path}`, {
      method,
      headers: body === undefined ? {} : { "Content-Type": "application/json" },
      body: body === undefined ? undefined : JSON.stringify(body),
    });
    const text = await response.text();
    return { status: response.status, json: text ? JSON.parse(text) : undefined };
  };

  const savedRow = (placeId: string) => db.savedPlaces.find((s) => s.ownerId === ME_ID && s.placeId === placeId);
  /** 내 지도에 저장했고 아직 방문 완료가 아닌 장소 · 저장하지 않은 장소 */
  const savedPlace = () => db.savedPlaces.find((s) => s.ownerId === ME_ID && s.visitStatus !== "VISITED")!.placeId;
  const unsavedPlaces = () => db.places.filter((p) => !savedRow(p.id)).map((p) => p.id);

  const create = (items: { placeId: string; fixedTime?: string | null }[]) =>
    call("POST", "/api/v1/plans", { title: " 테스트 ", date: "2026-12-12", region: "", memo: "", items });

  it("만들기: 계획 중, 공백 정리. 잘못된 입력은 백엔드와 같은 코드", async () => {
    const [a, b] = unsavedPlaces();
    const res = await create([{ placeId: a, fixedTime: "12:30" }, { placeId: b }]);
    expect(res.status).toBe(200);
    expect(res.json).toMatchObject({ title: "테스트", status: "PLANNING" });
    expect(res.json.items.map((i: { fixedTime: string | null }) => i.fixedTime)).toEqual(["12:30", null]);

    const bad: [unknown, number, string][] = [
      [{ date: "2026-12-12" }, 400, "PLAN_TITLE_REQUIRED"],
      [{ title: "a", date: "12/12" }, 400, "INVALID_PLAN_DATE"],
      [{ title: "a", date: "2026-12-12", items: [{ placeId: a, fixedTime: "25:00" }] }, 400, "INVALID_FIXED_TIME"],
      [{ title: "a", date: "2026-12-12", items: [{ placeId: a }, { placeId: a }] }, 400, "DUPLICATE_PLAN_PLACE"],
      [{ title: "a", date: "2026-12-12", items: [{ placeId: "nope" }] }, 404, "PLACE_NOT_FOUND"],
    ];
    for (const [body, status, code] of bad) {
      const r = await call("POST", "/api/v1/plans", body);
      expect([r.status, r.json.code]).toEqual([status, code]);
    }
    expect((await call("GET", "/api/v1/plans/nope")).json.code).toBe("PLAN_NOT_FOUND");
  });

  it("장소 목록 저장은 화면이 보낸 visited를 쓰지 않고, 상태는 PLANNING · UPCOMING만", async () => {
    const [a] = unsavedPlaces();
    const plan = (await create([{ placeId: a }])).json;
    const saved = await call("PUT", `/api/v1/plans/${plan.id}`, {
      items: [{ id: plan.items[0].id, placeId: a, fixedTime: null, visited: true }],
    });
    expect(saved.json.items[0]).toMatchObject({ id: plan.items[0].id, visited: false });

    expect((await call("PUT", `/api/v1/plans/${plan.id}`, { status: "DONE" })).json.code).toBe("INVALID_PLAN_STATUS");
    expect((await call("PUT", `/api/v1/plans/${plan.id}`, { status: "UPCOMING" })).json.status).toBe("UPCOMING");
    const empty = (await call("POST", "/api/v1/plans", { title: "빈", date: "2026-12-12" })).json;
    expect((await call("PUT", `/api/v1/plans/${empty.id}`, { status: "UPCOMING" })).json.code).toBe("EMPTY_PLAN");
  });

  it("방문 기록: 체크 안 한 곳은 남고, 저장한 곳만 방문 완료. 저장하지 않은 추가 장소는 저장하지 않음", async () => {
    const mine = savedPlace();
    const [other, extra] = unsavedPlaces();
    const plan = (await create([{ placeId: mine }, { placeId: other }])).json;

    const res = await call("POST", `/api/v1/plans/${plan.id}/visits`, {
      visitedItemIds: [plan.items[0].id],
      removedItemIds: [],
      extraPlaceIds: [extra],
    });

    expect(res.json.status).toBe("DONE");
    expect(res.json.items.map((i: { place: { id: string }; visited: boolean }) => [i.place.id, i.visited])).toEqual([
      [mine, true],
      [other, false],
      [extra, true],
    ]);
    expect(savedRow(mine)?.visitStatus).toBe("VISITED");
    expect(savedRow(extra)).toBeUndefined();
  });

  it("다녀온 일정 고치기: 방문 기록으로 빼기 · 추가, PUT은 409 PLAN_DONE, 모르는 항목은 PLAN_ITEM_NOT_FOUND", async () => {
    const [a, b, c] = unsavedPlaces();
    const plan = (await create([{ placeId: a }, { placeId: b }])).json;
    const [first, second] = plan.items.map((i: { id: string }) => i.id);
    await call("POST", `/api/v1/plans/${plan.id}/visits`, { visitedItemIds: [first], removedItemIds: [], extraPlaceIds: [] });

    expect((await call("PUT", `/api/v1/plans/${plan.id}`, { items: [] })).status).toBe(409);
    expect((await call("PUT", `/api/v1/plans/${plan.id}`, { status: "PLANNING" })).json.code).toBe("PLAN_DONE");

    const fixed = await call("POST", `/api/v1/plans/${plan.id}/visits`, {
      visitedItemIds: [first],
      removedItemIds: [second],
      extraPlaceIds: [c],
    });
    expect(fixed.json.items.map((i: { place: { id: string } }) => i.place.id)).toEqual([a, c]);

    const unknown = await call("POST", `/api/v1/plans/${plan.id}/visits`, { visitedItemIds: [], removedItemIds: [second] });
    expect([unknown.status, unknown.json.code]).toEqual([400, "PLAN_ITEM_NOT_FOUND"]);
    const empty = await call("POST", `/api/v1/plans/${plan.id}/visits`, { removedItemIds: fixed.json.items.map((i: { id: string }) => i.id) });
    expect(empty.json.code).toBe("EMPTY_PLAN");
  });
});
