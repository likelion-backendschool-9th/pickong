import type { ReactNode } from "react";
import { cn } from "@/shared/lib/cn";

/** 로고 원본(1248×1248)에서 그림이 있는 영역. 모든 레이어가 같은 viewBox를 써서 좌표가 정확히 겹칩니다 */
export const SPLASH_VIEW_BOX = "287 200 680 880";

/** 무대를 꽉 채우는 레이어. 움직임(className)은 감싼 div에 주고, 안의 SVG는 그리기만 합니다 */
export function SplashLayer({ className, children }: { className?: string; children: ReactNode }) {
  return (
    <div className={cn("splash-layer", className)}>
      <svg viewBox={SPLASH_VIEW_BOX} className="splash-svg" focusable="false">
        {children}
      </svg>
    </div>
  );
}

/** 움직임만 있는 묶음 레이어 (안에 다른 레이어를 겹침) */
export function SplashGroup({ className, children }: { className?: string; children: ReactNode }) {
  return <div className={cn("splash-layer", className)}>{children}</div>;
}
