/**
 * 추천 탭의 취향 줄기와 탐색 줄기를 섞음 (#602). 백엔드 RecommendationMixer와 같은 규칙:
 * 취향 탐색 취향 탐색 취향 순서(3 : 2)를 반복하고, 한쪽이 모자라면 다른 쪽으로 채움. 줄기 안에서는 받은 순서(최신순)를 지킴
 * mock은 인덱스 cursor라 한 페이지씩이 아니라 목록 전체를 한 번에 섞음 (limit이 5의 배수가 아니면 페이지 경계에서 백엔드와 조금 다를 수 있음)
 */
const PATTERN = 5;

export function mixTasteAndExplore<T>(taste: readonly T[], explore: readonly T[]): T[] {
  const mixed: T[] = [];
  let t = 0;
  let e = 0;
  for (let slot = 0; t < taste.length || e < explore.length; slot++) {
    const wantTaste = (slot % PATTERN) % 2 === 0;
    const hasTaste = t < taste.length;
    const hasExplore = e < explore.length;
    if (hasTaste && (wantTaste || !hasExplore)) mixed.push(taste[t++]);
    else if (hasExplore) mixed.push(explore[e++]);
  }
  return mixed;
}
