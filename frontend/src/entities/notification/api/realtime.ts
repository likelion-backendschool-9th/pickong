"use client";

import { useQueryClient, type QueryClient } from "@tanstack/react-query";
import { useEffect } from "react";
import { realtime } from "@/shared/realtime/connection";
import type { NotificationEventDto } from "./dto";
import { notificationKeys } from "./keys";

/**
 * 알림 실시간 (common_blueprint 5.16, 5.9).
 * - /user/queue/notifications 로 `NOTIFICATION_CREATED`가 오면 안 읽은 수 · 목록을 HTTP로 다시 불러옵니다(소식에 내용이 없음).
 * - 끊긴 동안의 소식은 다시 오지 않으므로 (재)연결 · 탭 복귀 때도 다시 불러옵니다.
 * - 연결은 대화와 같은 하나를 씁니다. 연결 실패 뒤 확인 요청(probe)은 대화 실시간이 정하므로 여기서는 정하지 않습니다.
 */

const DESTINATION = "/user/queue/notifications";

const refresh = (qc: QueryClient) => qc.invalidateQueries({ queryKey: notificationKeys.all });

/** 이벤트 하나를 캐시에 반영합니다. 밖에서는 테스트만 부릅니다 (index.ts로 내보내지 않음). 모르는 type은 무시합니다. */
export function handleNotificationEvent(qc: QueryClient, event: NotificationEventDto | null | undefined) {
  if (event?.type === "NOTIFICATION_CREATED") void refresh(qc);
}

let installs = 0;
let uninstall: (() => void) | null = null;

function install(qc: QueryClient) {
  installs += 1;
  if (installs > 1) return;
  const release = realtime.acquire();
  const off = realtime.subscribe(DESTINATION, (body) => handleNotificationEvent(qc, body as NotificationEventDto));
  // 연결 · 구독 전에 생긴 알림도 놓치지 않게 (다시) 연결될 때마다 다시 불러옵니다
  const offConnected = realtime.onConnected(() => void refresh(qc));
  const onVisible = () => {
    if (document.visibilityState === "visible") void qc.invalidateQueries({ queryKey: notificationKeys.unread() });
  };
  document.addEventListener("visibilitychange", onVisible);
  uninstall = () => {
    document.removeEventListener("visibilitychange", onVisible);
    offConnected();
    off();
    release();
  };
}

function uninstallOnce() {
  installs -= 1;
  if (installs > 0) return;
  uninstall?.();
  uninstall = null;
}

/** 알림 실시간을 켭니다. 종 아이콘 · 알림 화면에서 부릅니다(여러 곳에서 불러도 구독은 하나). */
export function useNotificationRealtime() {
  const qc = useQueryClient();
  useEffect(() => {
    install(qc);
    return uninstallOnce;
  }, [qc]);
}
