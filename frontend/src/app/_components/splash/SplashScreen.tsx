"use client";

import { useEffect, useRef } from "react";
import { SplashArt } from "./SplashArt";
import { splashScript } from "./splashScript";
import { splashTotalMs } from "./splashTimeline";

const SCRIPT = splashScript({ allowForce: process.env.NODE_ENV !== "production" });
/** animationend를 받지 못해도(탭이 백그라운드 등) 표시 상태를 정리하는 시간 */
const FALLBACK_MS = splashTotalMs() + 1000;

/**
 * 첫 진입 스플래시. 루트 레이아웃의 body 맨 앞에 둡니다.
 *
 * - 서버는 항상 그려 두고, 재생 여부는 첫 화면 전에 인라인 스크립트가 정합니다(<html data-splash="play">).
 *   그래서 기존 페이지가 먼저 보였다가 덮이거나, 재생하지 않을 때 스플래시가 비치는 일이 없습니다.
 * - 아래 페이지는 평소처럼 렌더링 · 하이드레이션 · 데이터 조회를 하고, 사라지면 그 화면(또는 기존 로딩 UI)이 드러납니다.
 * - 사라지는 것까지 CSS가 하므로 JS가 실패해도 화면을 가리지 않습니다. JS는 끝난 뒤 속성만 정리합니다.
 * - 클라이언트 이동에서는 루트 레이아웃이 다시 그려지지 않아 재생되지 않습니다.
 */
export function SplashScreen() {
  const playerRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    const root = document.documentElement;
    if (root.dataset.splash !== "play") return;
    const player = playerRef.current;
    const finish = () => {
      delete root.dataset.splash; // 덮개를 display: none으로 (다시 그려지지 않음)
    };
    const onEnd = (event: AnimationEvent) => {
      if (event.target === player) finish();
    };
    player?.addEventListener("animationend", onEnd);
    const timer = window.setTimeout(finish, FALLBACK_MS);
    return () => {
      player?.removeEventListener("animationend", onEnd);
      window.clearTimeout(timer);
    };
  }, []);

  return (
    <>
      {/* 서버 HTML에서만 실행되는 인라인 스크립트. 클라이언트에서는 type을 바꿔 React 경고를 피합니다(Next 가이드의 InlineScript) */}
      <script
        type={typeof window === "undefined" ? "text/javascript" : "text/plain"}
        suppressHydrationWarning
        dangerouslySetInnerHTML={{ __html: SCRIPT }}
      />
      <div className="splash-overlay" aria-hidden>
        <SplashArt ref={playerRef} />
      </div>
    </>
  );
}
