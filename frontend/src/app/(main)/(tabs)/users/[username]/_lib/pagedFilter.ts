/**
 * 무한 스크롤 목록을 화면에서 한 번 더 거를 때(공개 범위 필터, 장소가 있는 게시물만) 무엇을 보여 줄지 정함
 * 지금까지 받은 페이지에 맞는 항목이 없어도 다음 페이지가 있으면 계속 불러와야 됨
 * (첫 페이지 30개가 모두 걸러져도 2페이지에 맞는 게 있을 수 있음)
 *
 * list:      맞는 항목이 있음 → 목록 + 맨 아래 다음 페이지 감지
 * searching: 아직 맞는 항목이 없지만 다음 페이지가 있음 → 불러오는 중 표시 + 다음 페이지 감지
 * empty:     더 불러올 페이지도 없음 → 빈 화면
 */
export type PagedFilterView = "list" | "searching" | "empty";

export function pagedFilterView(matchedCount: number, hasNextPage: boolean): PagedFilterView {
  if (matchedCount > 0) return "list";
  return hasNextPage ? "searching" : "empty";
}
