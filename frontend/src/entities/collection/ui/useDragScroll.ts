"use client";

import { useEffect, type RefObject } from "react";
import { DRAG_THRESHOLD, inertiaStep, recentSamples, releaseVelocity, type PointerSample } from "./dragScroll";

/**
 * 가로 스크롤 줄을 마우스로 끌어서 움직이고, 놓으면 관성으로 미끄러지게 합니다 (#605).
 * 스크롤바를 숨긴 칩 줄은 일반 마우스(세로 휠만 있음)로는 옆으로 갈 방법이 없어서 넣었습니다.
 * - 마우스만: 터치 · 트랙패드는 브라우저 기본 스크롤 그대로
 * - DRAG_THRESHOLD보다 적게 움직이고 놓으면 그냥 클릭(칩 선택). 끌었으면 놓은 직후의 클릭은 무시
 * - 처음부터 포인터를 잡으면(pointer capture) 클릭이 칩에 가지 않으므로, 끌기가 시작된 뒤에 잡음
 * - 미끄러지는 중에 다시 누르거나 휠을 굴리면 멈추고, 끝에 닿아도 멈춤
 * - 동작 줄이기(prefers-reduced-motion)를 켠 사용자는 관성 없이 끌기만
 * - 끄는 동안 줄에 data-dragging을 붙임 (커서 모양)
 *
 * @param enabled false면 아무것도 하지 않음 (여러 줄로 감아 가로 스크롤이 없을 때)
 */
export function useDragScroll(ref: RefObject<HTMLElement | null>, enabled: boolean) {
  useEffect(() => {
    const el = ref.current;
    if (!el || !enabled) return;

    let drag: { id: number; startX: number; startLeft: number; moved: boolean; samples: PointerSample[] } | null = null;
    let frame = 0;
    const stopInertia = () => {
      cancelAnimationFrame(frame);
      frame = 0;
    };

    const glide = (pointerVelocity: number) => {
      // 포인터를 왼쪽으로 밀면 내용은 오른쪽(scrollLeft +)으로 갑니다
      let velocity = -pointerVelocity;
      let last = performance.now();
      const tick = (now: number) => {
        const step = inertiaStep(velocity, now - last);
        last = now;
        const before = el.scrollLeft;
        if (!step.done) el.scrollLeft = before + step.distance;
        if (step.done || el.scrollLeft === before) {
          frame = 0;
          return;
        }
        velocity = step.velocity;
        frame = requestAnimationFrame(tick);
      };
      frame = requestAnimationFrame(tick);
    };

    const onPointerDown = (e: PointerEvent) => {
      stopInertia();
      if (e.pointerType !== "mouse" || e.button !== 0 || el.scrollWidth <= el.clientWidth) return;
      drag = { id: e.pointerId, startX: e.clientX, startLeft: el.scrollLeft, moved: false, samples: [{ t: e.timeStamp, x: e.clientX }] };
    };

    const onPointerMove = (e: PointerEvent) => {
      if (!drag || e.pointerId !== drag.id) return;
      const dx = e.clientX - drag.startX;
      if (!drag.moved) {
        if (Math.abs(dx) < DRAG_THRESHOLD) return;
        drag.moved = true;
        el.setPointerCapture?.(e.pointerId);
        el.dataset.dragging = "";
      }
      el.scrollLeft = drag.startLeft - dx;
      drag.samples = recentSamples([...drag.samples, { t: e.timeStamp, x: e.clientX }], e.timeStamp);
    };

    const finish = (e: PointerEvent, slide: boolean) => {
      if (!drag || e.pointerId !== drag.id) return;
      const ended = drag;
      drag = null;
      if (!ended.moved) return;
      delete el.dataset.dragging;
      // 끌다가 놓은 직후의 클릭은 칩 선택이 아님
      const swallow = (ev: MouseEvent) => {
        ev.preventDefault();
        ev.stopPropagation();
      };
      el.addEventListener("click", swallow, { capture: true, once: true });
      setTimeout(() => el.removeEventListener("click", swallow, { capture: true }), 0);
      if (slide && !window.matchMedia?.("(prefers-reduced-motion: reduce)").matches) {
        const velocity = releaseVelocity(ended.samples, e.timeStamp);
        if (velocity !== 0) glide(velocity);
      }
    };
    const onPointerUp = (e: PointerEvent) => finish(e, true);
    const onPointerCancel = (e: PointerEvent) => finish(e, false);

    el.addEventListener("pointerdown", onPointerDown);
    el.addEventListener("pointermove", onPointerMove);
    el.addEventListener("pointerup", onPointerUp);
    el.addEventListener("pointercancel", onPointerCancel);
    el.addEventListener("wheel", stopInertia, { passive: true });
    return () => {
      stopInertia();
      delete el.dataset.dragging;
      el.removeEventListener("pointerdown", onPointerDown);
      el.removeEventListener("pointermove", onPointerMove);
      el.removeEventListener("pointerup", onPointerUp);
      el.removeEventListener("pointercancel", onPointerCancel);
      el.removeEventListener("wheel", stopInertia);
    };
  }, [ref, enabled]);
}
