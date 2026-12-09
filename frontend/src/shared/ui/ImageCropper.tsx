"use client";

import { useEffect, useRef, useState, type KeyboardEvent, type PointerEvent as ReactPointerEvent } from "react";
import { imagePlacement, panView, zoomView, type CropView, type Size } from "@/shared/lib/crop";
import { cn } from "@/shared/lib/cn";

/** 키보드로 옮기는 거리(px) · 확대 단계 */
const KEY_STEP = 12;
const KEY_ZOOM = 1.15;
/** 휠 한 칸(deltaY 100)에 약 1.2배 */
const WHEEL_SPEED = 0.0018;

interface Point {
  x: number;
  y: number;
}

/**
 * 사진 위치 맞추기: 정해진 비율 틀 안에서 사진을 끌어 보일 영역을 고름
 * - 끌기(손가락 · 마우스), 두 손가락 벌리기 · 휠로 확대, 키보드 화살표 · +/-
 * - 고른 영역(view)은 부모가 들고 있고, 자르기는 올릴 때 shared/lib/image의 cropImage로 함
 * - shape="circle"이면 원 밖을 어둡게 덮어 프로필 사진처럼 보여 줌 (자르는 영역은 같은 정사각형)
 * 부모가 폭을 정하고, 높이는 aspect로 정해짐
 */
export function ImageCropper({
  src,
  view,
  onViewChange,
  aspect = 1,
  shape = "rect",
  className,
}: {
  src: string;
  view: CropView;
  onViewChange: (view: CropView) => void;
  /** 틀 가로/세로 */
  aspect?: number;
  shape?: "rect" | "circle";
  className?: string;
}) {
  const frameRef = useRef<HTMLDivElement>(null);
  // 사진 크기는 다 읽은 뒤에 알 수 있음. 사진이 바뀌면 다시 읽을 때까지 숨김
  const [loaded, setLoaded] = useState<{ src: string; size: Size } | null>(null);
  const [failed, setFailed] = useState<string | null>(null);
  const size = loaded?.src === src ? loaded.size : null;
  const [dragging, setDragging] = useState(false);

  // 손가락이 여러 번 움직이는 사이에 화면이 다시 그려지지 않아도 이어서 계산하도록 마지막 영역을 따로 들고 있음
  const latest = useRef(view);
  useEffect(() => {
    latest.current = view;
  }, [view]);
  const pointers = useRef(new Map<number, Point>());

  const apply = (next: CropView) => {
    latest.current = next;
    onViewChange(next);
  };
  const frameWidth = () => frameRef.current?.clientWidth || 1;

  // 휠 확대: React의 onWheel은 passive라 페이지 스크롤을 막지 못해 직접 붙임
  const sizeRef = useRef(size);
  useEffect(() => {
    sizeRef.current = size;
  }, [size]);
  const applyRef = useRef(apply);
  useEffect(() => {
    applyRef.current = apply;
  });
  useEffect(() => {
    const el = frameRef.current;
    if (!el) return;
    const onWheel = (e: WheelEvent) => {
      const s = sizeRef.current;
      if (!s) return;
      e.preventDefault();
      const v = latest.current;
      applyRef.current(zoomView(s, aspect, v, v.zoom * Math.exp(-e.deltaY * WHEEL_SPEED)));
    };
    el.addEventListener("wheel", onWheel, { passive: false });
    return () => el.removeEventListener("wheel", onWheel);
  }, [aspect]);

  const onPointerDown = (e: ReactPointerEvent<HTMLDivElement>) => {
    if (!size || (e.pointerType === "mouse" && e.button !== 0)) return;
    e.currentTarget.setPointerCapture(e.pointerId);
    pointers.current.set(e.pointerId, { x: e.clientX, y: e.clientY });
    setDragging(true);
  };

  const onPointerMove = (e: ReactPointerEvent<HTMLDivElement>) => {
    const prev = pointers.current.get(e.pointerId);
    if (!size || !prev) return;
    const points = [...pointers.current.entries()];
    const now = { x: e.clientX, y: e.clientY };
    if (points.length === 1) {
      pointers.current.set(e.pointerId, now);
      apply(panView(size, aspect, latest.current, now.x - prev.x, now.y - prev.y, frameWidth()));
      return;
    }
    // 두 손가락: 벌린 비율만큼 확대하고, 두 손가락 가운데가 움직인 만큼 옮김
    const other = points.find(([id]) => id !== e.pointerId)?.[1];
    if (!other) return;
    const before = Math.hypot(prev.x - other.x, prev.y - other.y);
    const after = Math.hypot(now.x - other.x, now.y - other.y);
    pointers.current.set(e.pointerId, now);
    const v = latest.current;
    const zoomed = before > 0 ? zoomView(size, aspect, v, (v.zoom * after) / before) : v;
    apply(panView(size, aspect, zoomed, (now.x - prev.x) / 2, (now.y - prev.y) / 2, frameWidth()));
  };

  const onPointerEnd = (e: ReactPointerEvent<HTMLDivElement>) => {
    pointers.current.delete(e.pointerId);
    if (pointers.current.size === 0) setDragging(false);
  };

  const onKeyDown = (e: KeyboardEvent<HTMLDivElement>) => {
    if (!size) return;
    const v = latest.current;
    const moves: Record<string, Point> = {
      ArrowUp: { x: 0, y: KEY_STEP },
      ArrowDown: { x: 0, y: -KEY_STEP },
      ArrowLeft: { x: KEY_STEP, y: 0 },
      ArrowRight: { x: -KEY_STEP, y: 0 },
    };
    if (moves[e.key]) {
      // 화살표 방향으로 보이는 영역이 움직이게 (사진은 반대로)
      apply(panView(size, aspect, v, moves[e.key].x, moves[e.key].y, frameWidth()));
    } else if (e.key === "+" || e.key === "=") {
      apply(zoomView(size, aspect, v, v.zoom * KEY_ZOOM));
    } else if (e.key === "-") {
      apply(zoomView(size, aspect, v, v.zoom / KEY_ZOOM));
    } else return;
    e.preventDefault();
  };

  const placement = size ? imagePlacement(size, aspect, view) : null;

  return (
    <div
      ref={frameRef}
      role="group"
      tabIndex={0}
      aria-label="사진 위치 맞추기. 끌어서 옮기고, 두 손가락으로 벌리거나 휠로 크기를 바꿔요. 키보드는 화살표와 +, -"
      className={cn("relative touch-none overflow-hidden bg-fill select-none outline-none focus-visible:ring-2 focus-visible:ring-primary", size && "cursor-grab active:cursor-grabbing", className)}
      style={{ aspectRatio: aspect }}
      onPointerDown={onPointerDown}
      onPointerMove={onPointerMove}
      onPointerUp={onPointerEnd}
      onPointerCancel={onPointerEnd}
      onKeyDown={onKeyDown}
    >
      {failed === src ? (
        <div className="flex h-full items-center justify-center px-6 text-center text-[13px] text-ink-sub">이 사진은 미리 볼 수 없어요.</div>
      ) : (
        // 크기 · 위치를 틀 대비 %로 직접 그려야 해서 next/image(fill) 대신 img를 씀. 기기 사진(blob:)이라 최적화 대상도 아님
        // eslint-disable-next-line @next/next/no-img-element
        <img
          key={src}
          src={src}
          alt=""
          draggable={false}
          onLoad={(e) => setLoaded({ src, size: { width: e.currentTarget.naturalWidth, height: e.currentTarget.naturalHeight } })}
          onError={() => setFailed(src)}
          className={cn("pointer-events-none absolute max-w-none", !placement && "opacity-0")}
          style={
            placement
              ? { left: `${placement.left}%`, top: `${placement.top}%`, width: `${placement.width}%`, height: `${placement.height}%` }
              : undefined
          }
        />
      )}

      {/* 끄는 동안 3등분 안내선 */}
      {dragging && (
        <div className="pointer-events-none absolute inset-0" aria-hidden>
          <span className="absolute inset-y-0 left-1/3 w-px bg-white/60" />
          <span className="absolute inset-y-0 left-2/3 w-px bg-white/60" />
          <span className="absolute inset-x-0 top-1/3 h-px bg-white/60" />
          <span className="absolute inset-x-0 top-2/3 h-px bg-white/60" />
        </div>
      )}
      {shape === "circle" && (
        <div className="pointer-events-none absolute inset-0 rounded-full shadow-[0_0_0_9999px_var(--color-scrim)] ring-1 ring-white/70" aria-hidden />
      )}
    </div>
  );
}
