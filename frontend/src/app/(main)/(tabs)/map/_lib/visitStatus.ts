import type { SavedPlace } from "@/entities/place";

type VisitStatus = SavedPlace["visitStatus"];

/** 한 곳의 방문 상태 전환: 방문 완료 ↔ 가고 싶은 곳 */
export function toggledVisitStatus(status: VisitStatus): VisitStatus {
  return status === "VISITED" ? "WANT_TO_GO" : "VISITED";
}

/**
 * 선택 관리에서 [방문 완료] 버튼이 바꿀 상태
 * 고른 곳이 모두 방문 완료면 되돌리기(가고 싶은 곳), 하나라도 아니면 방문 완료로 표시
 */
export function bulkVisitTarget(selected: Pick<SavedPlace, "visitStatus">[]): VisitStatus {
  return selected.length > 0 && selected.every((s) => s.visitStatus === "VISITED") ? "WANT_TO_GO" : "VISITED";
}
