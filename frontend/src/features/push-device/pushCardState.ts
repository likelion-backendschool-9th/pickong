import type { PushSupport } from "@/shared/push";

/**
 * 푸시 설정 화면의 '이 기기' 카드에 보일 상태 (순수 함수).
 * - `on`: 이 브라우저가 등록돼 있고 권한도 있음
 * - `off`: 받을 수 있지만 아직 등록 안 함(권한을 묻기 전이거나, 허용했지만 등록 기록이 없음) → '알림 받기' 버튼
 * - `denied`: 브라우저에서 알림을 막음 → 브라우저 설정에서 허용하라는 안내
 */
export type PushCardState = "on" | "off" | "denied" | "needs-install" | "unsupported";

export function pushCardState(support: PushSupport, permission: NotificationPermission, registered: boolean): PushCardState {
  if (support === "needs-install") return "needs-install";
  if (support !== "supported") return "unsupported";
  if (permission === "denied") return "denied";
  return permission === "granted" && registered ? "on" : "off";
}
