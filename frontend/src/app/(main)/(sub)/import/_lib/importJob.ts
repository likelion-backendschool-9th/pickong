import type { ImportJob } from "../_api/mapper";

/** 링크를 읽지 못해서 실패한 경우. 본문을 직접 붙여넣으면 이어서 할 수 있습니다. */
const LINK_FAILURES = new Set([
  "SOURCE_BLOCKED",
  "SOURCE_UNREACHABLE",
  "SOURCE_NOT_FOUND",
  "SOURCE_NOT_SUPPORTED",
  "CONTENT_EMPTY",
]);

/**
 * 실패한 작업 뒤 보여 줄 입력 화면. 링크를 읽지 못했거나 텍스트로 시작했으면 텍스트 입력, 아니면(분석 실패) 링크 입력으로 돌아갑니다.
 * 문구는 서버의 failureReason을 그대로 씁니다.
 */
export function afterFailure(job: ImportJob): { mode: "url" | "text"; message: string } {
  const linkProblem = job.source.type === "URL" && LINK_FAILURES.has(job.failureCode ?? "");
  return {
    mode: linkProblem || job.source.type === "TEXT" ? "text" : "url",
    message: job.failureReason ?? "가져오는 중에 문제가 생겼어요. 잠시 후 다시 시도해 주세요.",
  };
}

/** 진행 상태를 읽지 못했을 때(작업이 정리됐거나 연결 문제) 돌아갈 입력 화면. 시작한 입력 방식을 유지합니다. */
export function afterPollingError(job: ImportJob | null): { mode: "url" | "text"; message: string } {
  return {
    mode: job?.source.type === "TEXT" ? "text" : "url",
    message: "분석 결과를 불러오지 못했어요. 잠시 후 다시 시도해 주세요.",
  };
}

/**
 * 진행 화면의 단계 상태. job.step은 지금 진행 중인 단계(1부터, 시작 전 0)입니다.
 * @param index 화면 단계 순서 (0부터)
 */
export function stepState(step: number, index: number): "done" | "active" | "todo" {
  const active = Math.max(step, 1) - 1;
  if (index < active) return "done";
  return index === active ? "active" : "todo";
}

/** 진행률(%) — 끝난 단계 수 기준 */
export const progressPercent = (step: number, total: number) =>
  Math.round((Math.min(Math.max(step - 1, 0), total) / total) * 100);

/**
 * 저장 장소의 출처. 링크로 가져왔으면 원문 URL을 남기고(saved_places.source_url), 텍스트면 남길 주소가 없습니다.
 */
export function saveSource(job: ImportJob | null) {
  const isUrl = job?.source.type === "URL";
  return {
    type: "LINK_IMPORT" as const,
    refId: isUrl ? job.source.value : null,
    label: isUrl ? "링크에서 가져옴" : "직접 입력한 텍스트에서 가져옴",
  };
}

/** 내 지도에 저장한 결과와 그때 저장한 장소들 (#548) */
export interface SavedBatch<R> {
  placeIds: readonly string[];
  result: R;
}

/**
 * 컬렉션 담기만 실패해 다시 누를 때 앞서 저장한 결과를 다시 쓸지 (#548).
 * 저장한 장소와 지금 저장할 장소가 같을 때만(순서 무관) 다시 쓰고, 이전 단계에서 선택을 바꿨거나
 * 다른 링크를 가져왔으면 null을 돌려줘 새로 저장하게 합니다.
 */
export function reusableSaveResult<R>(saved: SavedBatch<R> | null, placeIds: readonly string[]): R | null {
  if (!saved) return null;
  const before = new Set(saved.placeIds);
  const now = new Set(placeIds);
  if (before.size !== now.size) return null;
  for (const id of now) if (!before.has(id)) return null;
  return saved.result;
}

/**
 * 가져온 장소를 내 지도에 저장한 뒤 고른 컬렉션에 담습니다 (#548). 저장 API는 컬렉션을 받지 않아 둘을 따로 부릅니다.
 * - 저장에 성공하면 담기 전에 onSaved로 저장 결과를 넘겨, 담기만 실패해 다시 눌렀을 때 저장을 되풀이하지 않게 합니다.
 * - 같은 장소로 저장한 적이 있으면(reusableSaveResult) 저장 API를 부르지 않고 그 결과를 씁니다.
 * - 저장 · 담기 중 실패하면 그 오류를 그대로 던집니다.
 */
export async function saveThenAddToCollections<R>({
  savedBatch,
  placeIds,
  collectionIds,
  save,
  addToCollections,
  onSaved,
}: {
  savedBatch: SavedBatch<R> | null;
  placeIds: readonly string[];
  collectionIds: readonly string[];
  save: () => Promise<R>;
  addToCollections: () => Promise<unknown>;
  onSaved: (batch: SavedBatch<R>) => void;
}): Promise<R> {
  const result = reusableSaveResult(savedBatch, placeIds) ?? (await save());
  onSaved({ placeIds, result });
  if (collectionIds.length) await addToCollections();
  return result;
}
