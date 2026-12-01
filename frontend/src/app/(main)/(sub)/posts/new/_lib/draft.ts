import type { Place } from "@/entities/place";

/** 고른 사진 한 장 */
export interface DraftPhoto {
  key: string;
  /** 화면 미리보기 주소 (기기 사진은 blob:, 예시 사진은 /images/...) */
  url: string;
  /** 기기에서 고른 원본 파일. 예시 사진은 없음 (게시할 때 url에서 읽음) */
  file?: File;
}

/**
 * 게시물에 넣은 장소 하나 (#308): 장소 + 그 장소에서 고른 사진 + 한마디
 * 장소 하나를 저장할 때마다 하나씩 생김. 이 순서가 게시물의 장소 순서
 */
export interface DraftStop {
  key: string;
  /** 장소. 장소 없이 사진 · 글만 올릴 때는 null */
  place: Place | null;
  /** 이 장소에서 고른 사진 (고른 순서). 없으면 피드에서 본문이 메모지로 보임 */
  photos: DraftPhoto[];
  /** 이 장소 본문. [장소마다 본문 다르게]를 켰을 때만 씀 */
  note: string;
}

/** 백엔드에 보낼 장소 하나 (CreateFeedRequest.sections[]) */
export interface DraftSectionInput {
  placeId: string | null;
  content: string | null;
  mediaFileIds: number[];
}

// 사진 key 번호. 모듈에 하나만 둬서 장소 화면을 다시 열어도 번호가 겹치지 않음
let photoSeq = 0;

/**
 * 새 사진 key. 업로드 기억(key → mediaId)과 React key로 쓰므로 작성 중 모든 사진에서 달라야 함
 * 화면마다 번호를 새로 세면 장소를 고칠 때 이미 있는 사진과 key가 겹쳐 다른 사진의 mediaId를 다시 씀
 */
export function newPhotoKey(): string {
  photoSeq += 1;
  return `photo-${photoSeq}`;
}

/** 게시물 전체 사진 · 장소 수 상한 (백엔드 Feed.MAX_PHOTOS · MAX_SECTIONS) */
export const MAX_PHOTOS = 10;
export const MAX_PLACES = 10;

/** 모든 장소의 사진 (장소 순서 → 고른 순서). 업로드는 이 순서로 함 */
export function allPhotos(stops: DraftStop[]): DraftPhoto[] {
  return stops.flatMap((s) => s.photos);
}

/**
 * 이 장소에서 더 고를 수 있는 사진 수 (게시물 전체 10장)
 * exceptKey: 지금 고치고 있는 장소. 그 장소의 사진은 빼고 셈 (고치는 중에는 그 장소 사진을 새로 고르므로)
 */
export function photosLeft(stops: DraftStop[], exceptKey: string | null): number {
  const used = stops.filter((s) => s.key !== exceptKey).reduce((sum, s) => sum + s.photos.length, 0);
  return Math.max(0, MAX_PHOTOS - used);
}

/** 장소 하나를 저장: 같은 key가 있으면 그 자리를 바꾸고, 없으면 끝에 붙임 */
export function saveStop(stops: DraftStop[], stop: DraftStop): DraftStop[] {
  return stops.some((s) => s.key === stop.key) ? stops.map((s) => (s.key === stop.key ? stop : s)) : [...stops, stop];
}

export function removeStop(stops: DraftStop[], key: string): DraftStop[] {
  return stops.filter((s) => s.key !== key);
}

/** 장소 순서 바꾸기. 범위를 벗어나면 그대로 */
export function moveStop(stops: DraftStop[], from: number, to: number): DraftStop[] {
  if (to < 0 || to >= stops.length) return stops;
  const next = stops.slice();
  const [item] = next.splice(from, 1);
  next.splice(to, 0, item);
  return next;
}

/**
 * 게시할 때 보낼 장소 목록 (#308). 장소 하나 = sections 하나
 * 장소 본문은 [장소마다 본문 다르게](split)를 켰을 때만 보냄. 끄면 null (게시물 본문 하나를 씀, 백엔드 규칙과 같음)
 *
 * @param mediaIds 사진 key → 올린 사진 id
 */
export function toSections(stops: DraftStop[], mediaIds: Map<string, number>, split: boolean): DraftSectionInput[] {
  return stops.map((s) => ({
    placeId: s.place?.id ?? null,
    content: split ? s.note.trim() : null,
    mediaFileIds: s.photos.map((p) => mediaIds.get(p.key) as number),
  }));
}

/** [장소마다 본문 다르게]를 켰을 때 확인: 모든 장소에 본문이 있어야 함 (백엔드 FEED_SECTION_CONTENT_REQUIRED). 문제없으면 null */
export function splitContentError(stops: DraftStop[]): string | null {
  return stops.every((s) => s.note.trim()) ? null : "장소마다 본문을 써 주세요.";
}

/** [장소마다 본문 다르게]를 끌 때 [합치기]: 장소 본문을 장소 순서대로 빈 줄로 이어 붙임 (빈 본문은 건너뜀) */
export function mergeNotes(stops: DraftStop[]): string {
  return stops.map((s) => s.note.trim()).filter(Boolean).join("\n\n");
}

/** 장소 본문이 하나라도 있는지 (끌 때 합치기 · 지우기를 물을지) */
export function hasNotes(stops: DraftStop[]): boolean {
  return stops.some((s) => s.note.trim());
}

/** "성수 카페 사진 2 · 안양 식당 사진 없음" — 게시글 작성 화면의 장소 요약 */
export function summarizeStops(stops: DraftStop[]): string {
  return stops
    .map((s) => `${s.place?.name ?? "장소 없음"} ${s.photos.length ? `사진 ${s.photos.length}` : "사진 없음"}`)
    .join(" · ");
}

/** 본문 확인. 백엔드 CreateFeedRequest가 게시물 본문을 요구해서 비면 게시할 수 없음. 문제없으면 null */
export function contentError(content: string): string | null {
  return content.trim() ? null : "본문을 입력해 주세요.";
}
