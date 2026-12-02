import type { PlanRow } from "./types.ts";

export const plans: PlanRow[] = [
  {
    id: "plan-1",
    ownerId: "u-seoyeon",
    title: "성수에서 보내는 토요일",
    date: "2026-11-21",
    region: "성수동",
    memo: "친구 1명 · 많이 걷지 않는 동선",
    status: "PLANNING",
    items: [
      { id: "pi-1", placeId: "p-salt", fixedTime: null, visited: false },
      { id: "pi-2", placeId: "p-yeonmu", fixedTime: null, visited: false },
      { id: "pi-3", placeId: "p-rest-a", fixedTime: "12:30", visited: false },
      { id: "pi-4", placeId: "p-onyu", fixedTime: null, visited: false },
      { id: "pi-5", placeId: "p-gyeol", fixedTime: null, visited: false },
      { id: "pi-6", placeId: "p-cinema", fixedTime: "17:00", visited: false },
    ],
  },
  {
    id: "plan-2",
    ownerId: "u-seoyeon",
    title: "서울숲 가을 산책",
    date: "2026-11-07",
    region: "서울숲",
    memo: "",
    status: "DONE",
    items: [
      { id: "pi-21", placeId: "p-forest", fixedTime: null, visited: true },
      { id: "pi-22", placeId: "p-book", fixedTime: null, visited: true },
      { id: "pi-23", placeId: "p-onyu", fixedTime: null, visited: true },
      { id: "pi-24", placeId: "p-yeonmu", fixedTime: null, visited: false },
    ],
  },
];

