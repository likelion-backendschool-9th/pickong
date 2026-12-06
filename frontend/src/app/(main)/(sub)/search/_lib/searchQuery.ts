/**
 * 홈 검색(`/search`)의 탭 · 검색어 규칙 (#371).
 * 장소는 지도에서 검색하므로 탭은 게시물 · 사용자 · 컬렉션입니다(#365).
 *
 * 주소에는 원래 탭(`tab`)과 입력한 그대로의 검색어(`q`, `@` 포함)를 둡니다.
 * 보이는 탭은 검색어로 정합니다: 맨 앞이 `@`면 사용자 탭, 아니면 원래 탭.
 * 그래서 `@`를 지우면 따로 기억하지 않아도 원래 탭으로 돌아갑니다.
 */

export const SEARCH_TABS = ["post", "user", "collection"] as const;
export type SearchTab = (typeof SEARCH_TABS)[number];

export const DEFAULT_SEARCH_TAB: SearchTab = "post";

/** 주소의 `tab` 값. 없거나 모르는 값(예전 주소의 `place` 등)이면 게시물 탭입니다. */
export function parseSearchTab(value: string | null | undefined): SearchTab {
  return SEARCH_TABS.find((tab) => tab === value) ?? DEFAULT_SEARCH_TAB;
}

export type ResolvedSearch = {
  /** 화면에 선택돼 보이는 탭이자 검색할 대상 */
  activeTab: SearchTab;
  /** 서버에 보낼 검색어. 비면 검색하지 않습니다(`@`만 입력한 경우 포함) */
  query: string;
  /** 맨 앞에 `@`를 붙여 사용자를 찾는 중인지 */
  mention: boolean;
};

/**
 * 입력과 원래 탭으로 검색할 대상과 검색어를 정합니다.
 * 앞뒤 공백을 지운 뒤 맨 앞이 `@`면 사용자 검색이고, `@` 하나를 떼고 보냅니다(`@jaehyeok` → `jaehyeok`).
 * 서버도 맨 앞의 `@` 하나만 떼므로 같은 규칙입니다(common 5.20). 중간의 `@`(`a@b`)는 그대로 둡니다.
 */
export function resolveSearch(input: string, tab: SearchTab): ResolvedSearch {
  const trimmed = input.trim();
  if (trimmed.startsWith("@")) {
    return { activeTab: "user", query: trimmed.slice(1).trim(), mention: true };
  }
  return { activeTab: tab, query: trimmed, mention: false };
}

/**
 * 탭을 눌렀을 때의 다음 입력과 원래 탭.
 * `@`로 사용자를 찾는 중에 게시물 · 컬렉션 탭을 누르면 `@`를 떼고 그 탭으로 갑니다.
 * `@`를 그대로 두면 계속 사용자 탭으로 보여 탭을 눌러도 반응이 없는 것처럼 보이기 때문입니다.
 * 이미 보이는 탭을 다시 누르면 아무것도 바꾸지 않습니다.
 */
export function selectSearchTab(input: string, tab: SearchTab, next: SearchTab): { input: string; tab: SearchTab } {
  const { activeTab, mention } = resolveSearch(input, tab);
  if (next === activeTab) {
    return { input, tab };
  }
  if (mention) {
    return { input: input.trim().slice(1).trimStart(), tab: next };
  }
  return { input, tab: next };
}

/** 검색 화면 주소의 쿼리 문자열. 검색어가 비면 `q`를 뺍니다. */
export function searchParamsOf(tab: SearchTab, input: string): string {
  const params = new URLSearchParams({ tab });
  const q = input.trim();
  if (q) {
    params.set("q", q);
  }
  return params.toString();
}

/**
 * 주소의 쿼리 문자열이 바뀌었을 때, 화면이 쓴 것인지 바깥(링크 · 앞으로/뒤로 가기)에서 바뀐 것인지 가립니다.
 * `pending`은 화면이 `router.replace`로 요청했지만 아직 주소에 반영되지 않은 쿼리 문자열들입니다(요청한 순서).
 * 도착한 값이 그중 하나면 화면이 쓴 것이고, 그 값과 그보다 먼저 요청한 값은 목록에서 뺍니다.
 * 빠르게 연달아 요청해 이전 값이 늦게 도착해도 바깥 변경으로 잘못 보지 않기 위해 마지막 하나가 아니라 목록으로 둡니다.
 * 바깥에서 바뀌었으면 화면은 입력을 주소의 `q`로 맞춰야 합니다. 그러지 않으면 예전 입력으로 주소를 다시 덮어씁니다.
 */
export function receiveSearchParams(pending: readonly string[], current: string): { external: boolean; pending: string[] } {
  const index = pending.indexOf(current);
  if (index >= 0) {
    return { external: false, pending: pending.slice(index + 1) };
  }
  return { external: true, pending: [] };
}
