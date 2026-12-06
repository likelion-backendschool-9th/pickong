"use client";

import { useEffect } from "react";
import { recordVisit } from "./visit";

/** 하루 방문 기록 (#428). 화면에는 아무것도 그리지 않음 */
export function VisitBeacon() {
  useEffect(() => {
    let sentOn = "";
    const send = () => {
      // 관리자 화면은 서비스 방문으로 세지 않음
      if (document.visibilityState !== "visible" || window.location.pathname.startsWith("/admin")) return;
      const day = new Date().toDateString();
      if (day === sentOn) return;
      sentOn = day;
      void recordVisit().catch(() => {});
    };
    send();
    document.addEventListener("visibilitychange", send);
    return () => document.removeEventListener("visibilitychange", send);
  }, []);
  return null;
}
