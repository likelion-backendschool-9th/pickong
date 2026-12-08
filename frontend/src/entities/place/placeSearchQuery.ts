/** 호환 자모의 자음 범위 (ㄱ~ㅎ, 겹자음 포함) */
const CONSONANT_FIRST = "ㄱ".charCodeAt(0);
const CONSONANT_LAST = "ㅎ".charCodeAt(0);
/** 풀면 자음 두 개가 되는 겹자음. 백엔드 HangulQueryPolicy와 같은 목록입니다 */
const COMPOUND_CONSONANTS = "ㄳㄵㄶㄺㄻㄼㄽㄾㄿㅀㅄ";

/**
 * 검색어(앞뒤 공백 제외)가 한글 자음 한 글자뿐인지(`ㅂ`, `ㅆ`, #432). "북촌"을 치다가 `ㅂ`에서 잠깐 멈추면 나가는 검색어로,
 * 거의 모든 장소에 걸려 쓸모가 없어 서버도 빈 목록을 돌려줍니다(백엔드 `HangulQueryPolicy.isSingleInitialConsonant`와 같은 규칙).
 * 겹자음 한 글자(`ㅄ`)는 자음 두 개라 해당하지 않고, 한 음절(`성`) · 영문 · 숫자 한 글자도 아닙니다.
 */
export function isSingleInitialConsonant(query: string): boolean {
  const q = query.trim();
  if (q.length !== 1) return false;
  const code = q.charCodeAt(0);
  return code >= CONSONANT_FIRST && code <= CONSONANT_LAST && !COMPOUND_CONSONANTS.includes(q);
}

/** 장소 검색 요청을 보낼 검색어인지: 비어 있지 않고 자음 한 글자가 아님 */
export const isSearchablePlaceQuery = (query: string): boolean => query.trim().length > 0 && !isSingleInitialConsonant(query);

/** 자음 한 글자만 입력했을 때 결과 대신 보여 줄 안내 */
export const PLACE_SEARCH_TOO_SHORT_MESSAGE = "조금 더 입력해 주세요";
