"use client";

import { useEffect, useState } from "react";
import { opensKeyboard } from "./keyboard";

/**
 * 터치 기기에서 입력칸에 포커스가 있어 화면 키보드가 올라와 있는지.
 * iOS Safari는 하단 고정(fixed bottom) 요소를 키보드 위로 끌어올리므로, 이 값으로 하단바를 숨깁니다.
 * 마우스 · 트랙패드 기기(데스크톱)에서는 항상 false입니다.
 */
export function useKeyboardOpen() {
  const [open, setOpen] = useState(false);

  useEffect(() => {
    if (!window.matchMedia("(pointer: coarse)").matches) return;

    const onFocusIn = (e: FocusEvent) => setOpen(opensKeyboard(e.target as HTMLElement | null));
    // 입력칸끼리 포커스가 옮겨 갈 때 깜빡이지 않도록, 다음 포커스 대상(relatedTarget)으로 판단합니다.
    const onFocusOut = (e: FocusEvent) => setOpen(opensKeyboard(e.relatedTarget as HTMLElement | null));
    // 포커스된 입력칸이 화면 이동으로 사라지면 focusout이 오지 않을 수 있어, 키보드가 닫히며 화면 크기가 바뀔 때 다시 확인합니다.
    const onViewportResize = () => setOpen(opensKeyboard(document.activeElement as HTMLElement | null));

    document.addEventListener("focusin", onFocusIn);
    document.addEventListener("focusout", onFocusOut);
    window.visualViewport?.addEventListener("resize", onViewportResize);
    return () => {
      document.removeEventListener("focusin", onFocusIn);
      document.removeEventListener("focusout", onFocusOut);
      window.visualViewport?.removeEventListener("resize", onViewportResize);
    };
  }, []);

  return open;
}
