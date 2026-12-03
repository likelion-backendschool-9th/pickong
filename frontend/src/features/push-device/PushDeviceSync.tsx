"use client";

import { useEffect } from "react";
import { syncPushDevice } from "./pushDevice";

/**
 * 앱을 열 때 이 브라우저의 푸시 등록을 맞춥니다(이미 허용한 경우만, common 5.20). 그리는 것은 없습니다.
 * 로그인한 회원의 화면(탭 레이아웃)에 둡니다.
 */
export function PushDeviceSync() {
  useEffect(() => {
    void syncPushDevice();
  }, []);
  return null;
}
