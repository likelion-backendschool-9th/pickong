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

  it("동선 추천 (#395): 항목 id를 추천 순서로 돌려주고 DB는 바꾸지 않음. 남의 · 없는 일정은 404", async () => {
    const [a, b, c, d] = unsavedPlaces();
    const plan = (await create([{ placeId: a }, { placeId: b }, { placeId: c }, { placeId: d }])).json;
    const ids = plan.items.map((i: { id: string }) => i.id);

    const res = await call("GET", `/api/v1/plans/${plan.id}/route-suggestion`);
    expect(res.status).toBe(200);
    expect(res.json.itemIds[0]).toBe(ids[0]);
    expect([...res.json.itemIds].sort()).toEqual([...ids].sort());
    expect(res.json.suggestedMinutes).toBeLessThanOrEqual(res.json.currentMinutes);
    expect(res.json).toMatchObject({ estimated: true, improved: res.json.suggestedMinutes < res.json.currentMinutes });
    expect((await call("GET", `/api/v1/plans/${plan.id}`)).json.items.map((i: { id: string }) => i.id)).toEqual(ids);

    expect((await call("GET", "/api/v1/plans/nope/route-suggestion")).json.code).toBe("PLAN_NOT_FOUND");
  });

  it("동선 구간 (#405): 보낸 순서대로 구간, 항목이 빠졌거나 겹치면 400 PLAN_ITEM_NOT_FOUND", async () => {
    const [a, b, c] = unsavedPlaces();
    const plan = (await create([{ placeId: a }, { placeId: b }, { placeId: c }])).json;
    const ids: string[] = plan.items.map((i: { id: string }) => i.id);

    const res = await call("GET", `/api/v1/plans/${plan.id}/route-legs?itemIds=${[ids[2], ids[0], ids[1]].join(",")}`);
    expect(res.status).toBe(200);
    expect(res.json.legs.map((l: { fromItemId: string; toItemId: string }) => [l.fromItemId, l.toItemId])).toEqual([
      [ids[2], ids[0]],
      [ids[0], ids[1]],
    ]);
    expect(res.json.totalMinutes).toBe(res.json.legs[0].minutes + res.json.legs[1].minutes);

    for (const bad of [[ids[0], ids[1]], [ids[0], ids[1], ids[1]], [ids[0], ids[1], "nope"]]) {
      const r = await call("GET", `/api/v1/plans/${plan.id}/route-legs?itemIds=${bad.join(",")}`);
      expect([r.status, r.json.code]).toEqual([400, "PLAN_ITEM_NOT_FOUND"]);
    }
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

  it("날짜 바꾸기 (#495): 상태는 그대로, 형식이 틀리면 INVALID_PLAN_DATE", async () => {
    const [a] = unsavedPlaces();
    const plan = (await create([{ placeId: a }])).json;
    await call("PUT", `/api/v1/plans/${plan.id}`, { status: "UPCOMING" });

    const moved = await call("PUT", `/api/v1/plans/${plan.id}`, { date: "2026-12-19" });
    expect(moved.json).toMatchObject({ date: "2026-12-19", status: "UPCOMING" });
    expect((await call("PUT", `/api/v1/plans/${plan.id}`, { date: "12월 20일" })).json.code).toBe("INVALID_PLAN_DATE");
    expect((await call("GET", `/api/v1/plans/${plan.id}`)).json.date).toBe("2026-12-19");
  });

  type Row = { id: string; place: { id: string }; visited: boolean };
  const visits = (planId: string, items: { id: string | null; placeId: string; visited: boolean }[]) =>
    call("POST", `/api/v1/plans/${planId}/visits`, { items });

  it("방문 기록: 체크 안 한 곳은 남고, 저장한 곳만 방문 완료. 저장하지 않은 추가 장소는 저장하지 않음", async () => {
    const mine = savedPlace();
    const [other, extra] = unsavedPlaces();
    const plan = (await create([{ placeId: mine }, { placeId: other }])).json;
    const [first, second] = plan.items as Row[];

    const res = await visits(plan.id, [
      { id: first.id, placeId: mine, visited: true },
      { id: second.id, placeId: other, visited: false },
      { id: null, placeId: extra, visited: true },
    ]);

    expect(res.json.status).toBe("DONE");
    expect(res.json.items.map((i: Row) => [i.place.id, i.visited])).toEqual([
      [mine, true],
      [other, false],
      [extra, true],
    ]);
    expect(savedRow(mine)?.visitStatus).toBe("VISITED");
    expect(savedRow(extra)).toBeUndefined();
  });

  it("다녀온 일정 고치기: 보낸 순서대로 옮기고, 목록에 없는 곳은 빼고, PUT은 409 PLAN_DONE", async () => {
    const [a, b, c] = unsavedPlaces();
    const plan = (await create([{ placeId: a }, { placeId: b }])).json;
    const [first, second] = plan.items as Row[];
    await visits(plan.id, [
      { id: first.id, placeId: a, visited: true },
      { id: second.id, placeId: b, visited: false },
    ]);

    expect((await call("PUT", `/api/v1/plans/${plan.id}`, { items: [] })).status).toBe(409);
    expect((await call("PUT", `/api/v1/plans/${plan.id}`, { status: "PLANNING" })).json.code).toBe("PLAN_DONE");
    expect((await call("PUT", `/api/v1/plans/${plan.id}`, { date: "2026-12-13" })).json.code).toBe("PLAN_DONE");

    const fixed = await visits(plan.id, [
      { id: null, placeId: c, visited: true },
      { id: first.id, placeId: a, visited: true },
    ]);
    expect(fixed.json.items.map((i: Row) => i.place.id)).toEqual([c, a]);
    expect(fixed.json.items[1].id).toBe(first.id);

    const gone = await visits(plan.id, [{ id: second.id, placeId: b, visited: true }]);
    expect([gone.status, gone.json.code]).toEqual([400, "PLAN_ITEM_NOT_FOUND"]);
    const mismatch = await visits(plan.id, [{ id: first.id, placeId: c, visited: true }]);
    expect(mismatch.json.code).toBe("PLAN_ITEM_NOT_FOUND");
    expect((await visits(plan.id, [])).json.code).toBe("EMPTY_PLAN");
  });
});
