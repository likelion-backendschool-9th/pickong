import { EmptyState } from "@/shared/ui/display";

/** 서버가 아직 이 통계를 보내지 않을 때. 오류가 아니라 준비 중이라는 안내이고 숫자는 만들지 않음 */
export function BackendPending() {
  return <EmptyState title="아직 준비 중이에요" description="서버에서 이 정보를 아직 보내 주지 않아요. 서버가 준비되면 이 화면에 나타나요." />;
}
