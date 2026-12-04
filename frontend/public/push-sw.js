/*
 * 푸시 알림 서비스 워커 (#383, common 5.21). src/shared/push/webPush.ts가 등록합니다.
 *
 * FCM이 보낸 메시지({ notification: { title, body, tag }, data: { type, link } })를 알림으로 띄우고,
 * 누르면 data.link(우리 사이트 안 경로)를 엽니다. 앱이 앞에 떠 있으면(포커스된 창이 있으면) 띄우지 않습니다.
 * 종 아이콘 · 대화 목록이 실시간(STOMP)으로 바뀌기 때문입니다.
 *
 * 번들을 거치지 않는 정적 파일이라 src의 코드를 쓰지 않습니다.
 */

const APP_NAME = "찜콩";

/** 우리 사이트 안 경로만 (/로 시작하고 //로 시작하지 않음). 아니면 첫 화면 */
function safeLink(link) {
  return typeof link === "string" && link.startsWith("/") && !link.startsWith("//") ? link : "/";
}

self.addEventListener("push", (event) => {
  let payload = {};
  try {
    payload = event.data ? event.data.json() : {};
  } catch {
    payload = {};
  }
  const notification = payload.notification || {};
  const data = payload.data || {};

  event.waitUntil(
    (async () => {
      const windows = await self.clients.matchAll({ type: "window", includeUncontrolled: true });
      if (windows.some((client) => client.focused)) return;
      await self.registration.showNotification(notification.title || APP_NAME, {
        body: notification.body || "",
        // 같은 tag(같은 대화방)는 하나로 겹치고, 새 알림이 오면 다시 알려 줌
        tag: notification.tag || undefined,
        renotify: Boolean(notification.tag),
        icon: "/icons/icon-192.png",
        data: { link: safeLink(data.link) },
      });
    })(),
  );
});

self.addEventListener("notificationclick", (event) => {
  event.notification.close();
  const url = new URL(safeLink(event.notification.data && event.notification.data.link), self.location.origin).href;

  event.waitUntil(
    (async () => {
      const windows = await self.clients.matchAll({ type: "window", includeUncontrolled: true });
      const existing = windows.find((client) => new URL(client.url).origin === self.location.origin);
      if (existing) {
        await existing.focus();
        if ("navigate" in existing) await existing.navigate(url);
        return;
      }
      await self.clients.openWindow(url);
    })(),
  );
});

// 새 버전이 오면 기다리지 않고 바로 바꿉니다 (푸시만 다루므로 페이지 캐시가 없음)
self.addEventListener("install", () => self.skipWaiting());
self.addEventListener("activate", (event) => event.waitUntil(self.clients.claim()));
