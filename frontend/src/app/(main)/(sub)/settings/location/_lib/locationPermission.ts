/**
 * 브라우저 위치 권한 상태 (#482, 설정 > 위치 권한).
 * - granted · denied · prompt: Permissions API 값
 * - unknown: 위치는 쓸 수 있지만 권한 상태를 물어볼 수 없는 브라우저
 * - unavailable: 이 환경에서는 위치를 쓸 수 없음
 */
export type LocationPermission = "granted" | "denied" | "prompt" | "unknown" | "unavailable";

export interface LocationPermissionView {
  label: string;
  description: string;
  tone: "ok" | "warning" | "neutral";
  /** '위치 권한 요청' 버튼을 보여 줄지 (거부했으면 브라우저 설정에서만 바꿀 수 있음) */
  canRequest: boolean;
}

export function describeLocationPermission(state: LocationPermission): LocationPermissionView {
  switch (state) {
    case "granted":
      return { label: "허용됨", description: "지도에서 내 위치를 찾을 수 있어요.", tone: "ok", canRequest: false };
    case "denied":
      return {
        label: "허용 안 함",
        description: "내 위치를 찾을 수 없어요. 아래 방법으로 브라우저 설정에서 허용해 주세요.",
        tone: "warning",
        canRequest: false,
      };
    case "prompt":
      return {
        label: "아직 묻지 않음",
        description: "내 위치가 처음 필요할 때 브라우저가 허용할지 물어봐요.",
        tone: "neutral",
        canRequest: true,
      };
    case "unknown":
      return {
        label: "확인할 수 없음",
        description: "이 브라우저는 권한 상태를 알려 주지 않아요. 요청해 보면 알 수 있어요.",
        tone: "neutral",
        canRequest: true,
      };
    case "unavailable":
      return { label: "사용할 수 없음", description: "이 환경에서는 위치를 쓸 수 없어요.", tone: "neutral", canRequest: false };
  }
}

/** Permissions API의 state 문자열 → 화면 상태 (모르는 값은 unknown) */
export function toLocationPermission(state: string): LocationPermission {
  return state === "granted" || state === "denied" || state === "prompt" ? state : "unknown";
}
