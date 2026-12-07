/**
 * 장소 이름 검색 순위. 실제 상가 정보가 들어가면 "카페" 같은 검색어에 수천 곳이 걸리므로
 * 이름이 검색어와 가까운 곳부터 보여 줍니다.
 */

const norm = (s: string) => s.replace(/\s+/g, "").toLowerCase();

/** 한 번에 돌려주는 최대 장소 수 (백엔드 MapPlaceSearchUseCase.MAX_RESULTS와 같음, #432) */
export const PLACE_SEARCH_LIMIT = 8;

/** 풀면 자음 두 개가 되는 겹자음 (백엔드 HangulQueryPolicy와 같은 목록) */
const COMPOUND_CONSONANTS = "ㄳㄵㄶㄺㄻㄼㄽㄾㄿㅀㅄ";

/**
 * 검색어가 한글 자음 한 글자뿐인지(쌍자음 포함, 겹자음 제외). 백엔드는 이때 검색하지 않고 빈 목록을 돌려줍니다 (#432).
 * mock은 프론트 코드를 import하지 않으므로 같은 규칙을 여기에 따로 둡니다.
 */
export function isSingleInitialConsonant(query: string): boolean {
  const q = query.trim();
  return q.length === 1 && q >= "ㄱ" && q <= "ㅎ" && !COMPOUND_CONSONANTS.includes(q);
}

export interface SearchablePlace {
  name: string;
  region: string;
  address: string;
}

/** 0이 가장 가깝습니다. 일치하지 않으면 null */
export function matchRank(place: SearchablePlace, query: string): number | null {
  const q = norm(query);
  if (!q) return null;
  const name = norm(place.name);
  if (name === q) return 0;
  if (name.startsWith(q)) return 1;
  if (name.includes(q)) return 2;
  if (norm(place.region).includes(q)) return 3;
  if (norm(place.address).includes(q)) return 4;
  return null;
}

/** 검색어와 가까운 순서로 limit곳까지. 순위가 같으면 원래 순서(예시 장소 먼저)를 유지합니다. */
export function searchPlaces<T extends SearchablePlace>(places: T[], query: string, limit: number): T[] {
  return places
    .map((place, index) => ({ place, index, rank: matchRank(place, query) }))
    .filter((r): r is { place: T; index: number; rank: number } => r.rank !== null)
    .sort((a, b) => a.rank - b.rank || a.index - b.index)
    .slice(0, limit)
    .map((r) => r.place);
}
