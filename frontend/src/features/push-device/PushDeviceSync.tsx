"use client";

import { useEffect } from "react";
import { syncPushDevice } from "./pushDevice";
import { shouldResync } from "./resync";

/**
 * 앱을 열 때 이 브라우저의 푸시 등록을 맞춥니다(이미 허용한 경우만, common 5.21). 그리는 것은 없습니다.
 * 회원 화면 전체((main) 레이아웃)에 둬서, 푸시를 눌러 바로 여는 대화방 · 게시물 화면에서도 마지막 사용을 갱신합니다.
 * 서버는 오래 쓰지 않은 기기(마지막 사용 15일)를 지우므로, 탭을 며칠씩 켜 둔 채 쓰는 경우에도
 * 탭으로 돌아오거나(visibilitychange) 창에 다시 포커스가 오면(focus) 하루에 한 번 다시 등록합니다.
 * 로그인하지 않았으면 등록이 401로 실패하고, 실패는 화면에 알리지 않습니다.
 */
export function PushDeviceSync() {
  useEffect(() => {
    let lastSync = Date.now();
    void syncPushDevice();

    const resyncIfDue = () => {
      if (document.visibilityState !== "visible" || !shouldResync(lastSync, Date.now())) return;
      lastSync = Date.now();
      void syncPushDevice();
    };
    document.addEventListener("visibilitychange", resyncIfDue);
    window.addEventListener("focus", resyncIfDue);
    return () => {
      document.removeEventListener("visibilitychange", resyncIfDue);
      window.removeEventListener("focus", resyncIfDue);
    };
  }, []);
  return null;
}
