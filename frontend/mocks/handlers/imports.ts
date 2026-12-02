import { db, findPlace, ME_ID, nextId, placeDto } from "../db.ts";
import { isStorePlace } from "../fixtures/storePlaces.ts";
import { HttpError, notFound, RawResponse, type Route } from "../router.ts";

/**
 * AI 링크 가져오기 mock (common_blueprint 5.18 `/place-imports`).
 * 실제로는 백엔드가 비동기로 본문을 가져와 Gemini로 장소를 뽑고 우리 DB 장소와 맞추며, 프론트는 작업 상태를 polling합니다.
 * - step은 지금 진행 중인 단계(1 수집 · 2 추출 · 3 매칭 · 4 마무리)
 * - 확인이 필요한 후보는 matchedPlace가 null이고 비슷한 장소가 alternatives에 옴
 * - 우리 DB에 없고 주소가 있는 후보는 주소로 찾은 위치가 geocodedLocation에 옴
 * - URL에 "private" 또는 "login"이 들어 있으면 SOURCE_NOT_FOUND로 실패합니다.
 */
const STEP_MS = 900;
const STEPS = 4;
const TEXT_PREVIEW = 100;
const MAX_TEXT = 20_000;

interface Job {
  id: string;
  source: { type: "URL" | "TEXT"; value: string };
  startedAt: number;
  fail: boolean;
  canceled: boolean;
}

const jobs = new Map<string, Job>();

function candidate(
  extractedName: string,
  extractedAddress: string | null,
  evidence: string,
  matchedPlaceId: string | null,
  opts: {
    confidence: number;
    alternatives?: string[];
    duplicateOf?: string | null;
    geocodedLocation?: { lat: number; lng: number; roadAddress: string } | null;
  } = { confidence: 0.9 },
) {
  const matched = matchedPlaceId ? findPlace(matchedPlaceId)! : null;
  return {
    tempId: nextId("cand"),
    extractedName,
    extractedAddress,
    evidence,
    matchedPlace: matched ? placeDto(matched) : null,
    alternatives: (opts.alternatives ?? []).map((id) => placeDto(findPlace(id)!)),
    confidence: opts.confidence,
    needsReview: !matched,
    duplicateOf: opts.duplicateOf ?? null,
    alreadySaved: !!matched && db.savedPlaces.some((s) => s.ownerId === ME_ID && s.placeId === matched.id),
    geocodedLocation: opts.geocodedLocation ?? null,
  };
}

function buildCandidates(job: Job) {
  if (job.source.type === "URL") {
    const onyu = candidate("카페 온유", "서울 성동구 연무장길 12", "주말에 카페 온유에 다녀왔어요.", "p-onyu", { confidence: 1 });
    return [
      onyu,
      candidate("소품샵 모모", null, "근처 소품샵 모모도 좋아요.", "p-momo", { confidence: 0.92 }),
      candidate("노을 전망대", null, "노을 보러 전망대까지 걸었어요.", null, {
        confidence: 0.62,
        alternatives: ["p-forest-view", "p-noeul"],
      }),
      candidate("카페 온유", null, "온유는 다음에 또 갈래요.", "p-onyu", { confidence: 0.8, duplicateOf: onyu.tempId }),
      // 우리 DB에 없지만 주소로 위치를 찾은 후보 (행정안전부 API, 건물 기준 좌표)
      candidate("성수 골목 빵집", "서울 성동구 연무장길 33 1층", "골목 안쪽 빵집도 들렀어요.", null, {
        confidence: 0,
        geocodedLocation: { lat: 37.54332, lng: 127.05612, roadAddress: "서울특별시 성동구 연무장길 33" },
      }),
    ];
  }

  const text = job.source.value.replace(/\s+/g, "");
  // 실제 상가 정보(storePlaces)는 "다미"처럼 짧은 상호가 많아 본문 아무 곳에나 걸리므로, 예시 장소에서만 찾습니다.
  const found = db.places
    .filter((p) => !p.isCustom && p.category !== "STATION" && !isStorePlace(p.id))
    .filter((p) => text.includes(p.name.replace(/\s+/g, "")))
    .map((p) => candidate(p.name, p.region || null, p.name, p.id, { confidence: 0.8 }));
  if (text.includes("전망대") && !found.some((c) => c.matchedPlace?.category === "PHOTO_SPOT")) {
    found.push(candidate("전망대", null, "전망대", null, { confidence: 0.6, alternatives: ["p-forest-view", "p-noeul"] }));
  }
  return found;
}

function jobDto(job: Job) {
  const elapsed = Date.now() - job.startedAt;
  // 0: 시작 전, 1~4: 진행 중인 단계, 그 뒤 끝
  const running = Math.floor(elapsed / STEP_MS);
  const value = job.source.type === "TEXT" ? job.source.value.slice(0, TEXT_PREVIEW) : job.source.value;
  const base = { id: job.id, source: { type: job.source.type, value }, totalSteps: STEPS, candidates: [] };

  if (job.canceled) {
    return { ...base, status: "CANCELED" as const, step: Math.min(running, STEPS), failureCode: null, failureReason: null };
  }
  if (job.fail && running >= 1) {
    return {
      ...base,
      status: "FAILED" as const,
      step: 1,
      failureCode: "SOURCE_NOT_FOUND",
      failureReason: "글을 열 수 없어요. 로그인이 필요하거나 비공개인 글이면 본문을 직접 붙여넣어 주세요.",
    };
  }
  if (running <= STEPS) {
    return { ...base, status: "RUNNING" as const, step: running, failureCode: null, failureReason: null };
  }
  return { ...base, status: "DONE" as const, step: STEPS, failureCode: null, failureReason: null, candidates: buildCandidates(job) };
}

function findJob(id: string) {
  return jobs.get(id) ?? notFound("가져오기 작업");
}

export const importRoutes: Route[] = [
  {
    method: "POST",
    path: "/api/v1/place-imports",
    handler: ({ body }) => {
      const url = typeof body?.url === "string" ? body.url.trim() : "";
      const text = typeof body?.text === "string" ? body.text.trim() : "";
      if (url && text) throw new HttpError(400, "IMPORT_SOURCE_CONFLICT", "링크와 텍스트 중 하나만 보내 주세요.");
      if (!url && !text) throw new HttpError(400, "IMPORT_SOURCE_REQUIRED", "링크나 텍스트를 입력해 주세요.");
      if (url && !/^https?:\/\/\S+\.\S+/i.test(url)) {
        throw new HttpError(400, "INVALID_IMPORT_URL", "링크 형식을 확인해 주세요. (https://로 시작)");
      }
      if (text.length > MAX_TEXT) {
        throw new HttpError(400, "IMPORT_TEXT_TOO_LONG", "텍스트는 20,000자까지 붙여넣을 수 있어요.");
      }
      const job: Job = {
        id: nextId("import"),
        source: url ? { type: "URL", value: url } : { type: "TEXT", value: text },
        startedAt: Date.now(),
        fail: !!url && /private|login/i.test(url),
        canceled: false,
      };
      jobs.set(job.id, job);
      return new RawResponse(201, { "Content-Type": "application/json; charset=utf-8" }, JSON.stringify(jobDto(job)));
    },
  },
  {
    method: "GET",
    path: "/api/v1/place-imports/:id",
    delay: 80,
    handler: ({ params }) => jobDto(findJob(params.id)),
  },
  {
    method: "DELETE",
    path: "/api/v1/place-imports/:id",
    handler: ({ params }) => {
      const job = findJob(params.id);
      if (jobDto(job).status === "RUNNING") job.canceled = true;
      return undefined;
    },
  },
];
