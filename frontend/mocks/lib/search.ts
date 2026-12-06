/**
 * 통합 검색(`/api/v1/search`) mock 규칙. 백엔드 검색(common 5.20, #367 · #368 · #369)과 같은 대상 · 정렬 · 개수를 따릅니다.
 * 오타 · 초성 검색(pg_trgm)은 흉내 내지 않고 포함 검색만 합니다(#372).
 */

export const SEARCH_TYPES = ["user", "post", "collection"] as const;
export type SearchType = (typeof SEARCH_TYPES)[number];

/** 대상마다 최대 개수 */
export const SEARCH_LIMIT = 50;

export const isSearchType = (value: string | null): value is SearchType => SEARCH_TYPES.some((type) => type === value);

const compact = (s: string) => s.replace(/\s+/g, "").toLowerCase();

/** 완전 일치 0 · 앞부분 일치 1 · 포함 2 · 아니면 null */
function rank(target: string, q: string): number | null {
  if (target === q) return 0;
  if (target.startsWith(q)) return 1;
  if (target.includes(q)) return 2;
  return null;
}

/**
 * 사용자: 아이디(`username`)만, 대소문자 무시. 맨 앞의 `@` 하나는 뗍니다.
 * 완전 일치 > 앞부분 일치 > 포함, 같으면 아이디 오름차순.
 */
export function searchUsers<T extends { username: string }>(users: readonly T[], query: string): T[] {
  let q = query.trim();
  if (q.startsWith("@")) q = q.slice(1).trim();
  q = q.toLowerCase();
  if (!q) return [];
  return users
    .map((user) => ({ user, rank: rank(user.username.toLowerCase(), q) }))
    .filter((r): r is { user: T; rank: number } => r.rank !== null)
    .sort((a, b) => a.rank - b.rank || a.user.username.localeCompare(b.user.username))
    .slice(0, SEARCH_LIMIT)
    .map((r) => r.user);
}

export interface PostSearchDoc {
  id: string;
  createdAt: string;
  /** 본문 · 텍스트 항목 · 사진 한마디 */
  texts: readonly string[];
  /** 게시물에 올라간 장소 이름 */
  placeNames: readonly string[];
}

/**
 * 게시물: 글(본문 · 텍스트 항목 · 사진 한마디)은 대소문자만 무시하고 띄어쓰기는 그대로 비교합니다.
 * 장소 이름은 띄어쓰기도 무시합니다(`맥도날드 강남` → `한국맥도날드강남2호점`). 작성자는 찾지 않습니다.
 * 최신순(작성 시각, 같으면 id 내림차순).
 */
export function searchPosts<T extends PostSearchDoc>(docs: readonly T[], query: string): T[] {
  const q = query.trim().toLowerCase();
  const placeQ = compact(query);
  if (!q) return [];
  return docs
    .filter((doc) => doc.texts.some((t) => t.toLowerCase().includes(q)) || doc.placeNames.some((n) => compact(n).includes(placeQ)))
    .sort((a, b) => b.createdAt.localeCompare(a.createdAt) || b.id.localeCompare(a.id))
    .slice(0, SEARCH_LIMIT);
}

/**
 * 컬렉션: 제목만, 대소문자 · 띄어쓰기 무시(`성수카페` = `성수 카페`).
 * 완전 일치 > 앞부분 일치 > 포함, 같으면 최신순.
 */
export function searchCollections<T extends { title: string; createdAt: string }>(collections: readonly T[], query: string): T[] {
  const q = compact(query);
  if (!q) return [];
  return collections
    .map((collection) => ({ collection, rank: rank(compact(collection.title), q) }))
    .filter((r): r is { collection: T; rank: number } => r.rank !== null)
    .sort((a, b) => a.rank - b.rank || b.collection.createdAt.localeCompare(a.collection.createdAt))
    .slice(0, SEARCH_LIMIT)
    .map((r) => r.collection);
}
