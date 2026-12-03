import { pushSupportOf, type PushSupport } from "./pushSupport";

/**
 * 웹 푸시 (FCM). Firebase SDK는 이 폴더 밖에서 import하지 않습니다(지도 SDK · STOMP와 같은 경계, frontend_blueprint 8.11).
 * SDK는 처음 토큰을 받을 때만 불러와 첫 화면 번들에 넣지 않습니다.
 *
 * 받은 푸시는 Firebase의 서비스 워커가 아니라 우리 서비스 워커(public/push-sw.js)가 띄웁니다.
 * 설정값을 서비스 워커에 넣을 필요가 없고, 앱이 앞에 떠 있으면 띄우지 않는 규칙(common 5.21)을 직접 둘 수 있어서입니다.
 */

/** 서비스 워커 주소. 범위는 사이트 전체(/) */
export const PUSH_SERVICE_WORKER = "/push-sw.js";

const firebaseConfig = {
  apiKey: process.env.NEXT_PUBLIC_FIREBASE_API_KEY,
  projectId: process.env.NEXT_PUBLIC_FIREBASE_PROJECT_ID,
  messagingSenderId: process.env.NEXT_PUBLIC_FIREBASE_MESSAGING_SENDER_ID,
  appId: process.env.NEXT_PUBLIC_FIREBASE_APP_ID,
};
const vapidKey = process.env.NEXT_PUBLIC_FIREBASE_VAPID_KEY;

const configured = () => Object.values(firebaseConfig).every(Boolean) && !!vapidKey;

/** 이 브라우저에서 푸시를 받을 수 있는지. 서버에서 렌더링할 때는 unsupported */
export function pushSupport(): PushSupport {
  if (typeof window === "undefined") return "unsupported";
  return pushSupportOf({
    configured: configured(),
    userAgent: navigator.userAgent,
    standalone:
      window.matchMedia?.("(display-mode: standalone)").matches === true ||
      (navigator as Navigator & { standalone?: boolean }).standalone === true,
    hasPushApis: "serviceWorker" in navigator && "PushManager" in window && "Notification" in window,
    maxTouchPoints: navigator.maxTouchPoints ?? 0,
  });
}

/** 알림 권한. 알림 API가 없으면 denied로 봅니다 */
export function pushPermission(): NotificationPermission {
  return typeof Notification === "undefined" ? "denied" : Notification.permission;
}

/**
 * 알림 권한이 바뀌면 알려 줍니다(주소창 사이트 설정에서 허용 · 차단, 권한 창에서 고름). 새로고침 없이 화면이 바뀌게 합니다.
 * Permissions API의 change를 보내지 않는 브라우저를 위해 창으로 돌아올 때(focus)도 알립니다.
 */
export function onPushPermissionChange(listener: () => void): () => void {
  if (typeof window === "undefined") return () => {};
  let status: PermissionStatus | undefined;
  let stopped = false;
  navigator.permissions?.query({ name: "notifications" }).then(
    (s) => {
      if (stopped) return;
      status = s;
      s.addEventListener("change", listener);
    },
    () => {},
  );
  window.addEventListener("focus", listener);
  return () => {
    stopped = true;
    status?.removeEventListener("change", listener);
    window.removeEventListener("focus", listener);
  };
}

/** 권한을 묻습니다. iOS는 버튼을 누른 직후(사용자 동작 안)에서만 물을 수 있어 클릭 처리 안에서 부릅니다 */
export function requestPushPermission(): Promise<NotificationPermission> {
  return typeof Notification === "undefined" ? Promise.resolve("denied") : Notification.requestPermission();
}

/**
 * 이 브라우저의 FCM 토큰. 서비스 워커를 등록하고 권한이 있어야 합니다(없으면 Firebase가 오류).
 * 같은 브라우저 · 같은 서비스 워커면 같은 토큰을 돌려주고, Firebase가 바꾸면 새 토큰입니다.
 */
export async function getPushToken(): Promise<string> {
  const registration = await navigator.serviceWorker.register(PUSH_SERVICE_WORKER, { scope: "/" });
  const [{ initializeApp, getApps }, { getMessaging, getToken }] = await Promise.all([
    import("firebase/app"),
    import("firebase/messaging"),
  ]);
  const app = getApps()[0] ?? initializeApp(firebaseConfig);
  return getToken(getMessaging(app), { vapidKey, serviceWorkerRegistration: registration });
}
