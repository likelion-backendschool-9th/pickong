/**
 * 이 브라우저에서 웹 푸시를 받을 수 있는지 (Firebase를 불러오기 전에 판단하는 부분, 순수 함수).
 * - `not-configured`: Firebase 설정값(환경변수)이 없음
 * - `needs-install`: iPhone · iPad의 Safari 탭. 홈 화면에 추가한 앱(PWA, iOS 16.4 이상)에서만 받을 수 있음
 * - `unsupported`: 서비스 워커 · Push API · 알림 API가 없음
 */
export type PushSupport = "supported" | "unsupported" | "needs-install" | "not-configured";

export interface PushEnvironment {
  configured: boolean;
  userAgent: string;
  /** 홈 화면에 추가한 앱으로 열렸는지 (display-mode: standalone 또는 navigator.standalone) */
  standalone: boolean;
  /** 서비스 워커 · PushManager · Notification이 모두 있는지 */
  hasPushApis: boolean;
  /** iPadOS는 데스크톱 Safari처럼 보이므로 터치 지점 수로 구분 */
  maxTouchPoints: number;
}

export function pushSupportOf(env: PushEnvironment): PushSupport {
  if (!env.configured) return "not-configured";
  const ios = /iPhone|iPad|iPod/.test(env.userAgent) || (/Macintosh/.test(env.userAgent) && env.maxTouchPoints > 1);
  if (ios && !env.standalone) return "needs-install";
  return env.hasPushApis ? "supported" : "unsupported";
}
