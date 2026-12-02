/**
 * 같은 클릭 묶음에서 버튼이 아직 비활성화되기 전에 두 번째 요청이 나가지 않게,
 * React 상태가 반영되기 전에 동기적으로 진행 중 표시를 잡습니다.
 */
export function claimSubmit(inFlight: { current: boolean }, allowed: boolean) {
  if (!allowed || inFlight.current) return false;
  inFlight.current = true;
  return true;
}
