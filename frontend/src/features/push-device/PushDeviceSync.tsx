"use client";

import { useEffect } from "react";
import { syncPushDevice } from "./pushDevice";

/** 켜 둔 탭으로 돌아왔을 때 다시 등록하는 간격 */
const RESYNC_INTERVAL_MS = 24 * 60 * 60 * 1000;

/**
 * 앱을 열 때 이 브라우저의 푸시 등록을 맞춥니다(이미 허용한 경우만, common 5.21). 그리는 것은 없습니다.
 * 로그인한 회원의 화면(탭 레이아웃)에 둡니다.
 * 서버는 오래 쓰지 않은 기기(마지막 사용 15일)를 지우므로, 탭을 며칠씩 켜 둔 채 쓰는 경우에도
 * 탭으로 돌아왔을 때 하루에 한 번 다시 등록해 마지막 사용을 갱신합니다.
 */
export function PushDeviceSync() {
  useEffect(() => {
    let lastSync = Date.now();
    void syncPushDevice();

    const onVisible = () => {
      if (document.visibilityState !== "visible" || Date.now() - lastSync < RESYNC_INTERVAL_MS) return;
      lastSync = Date.now();
      void syncPushDevice();
    };
    document.addEventListener("visibilitychange", onVisible);
    return () => document.removeEventListener("visibilitychange", onVisible);
  }, []);
  return null;
}
