import type { CSSProperties, Ref } from "react";
import { cn } from "@/shared/lib/cn";
import { PinDropRipple } from "./PinDropRipple";
import "./splash.css";
import { SplashGroup, SplashLayer } from "./SplashLayer";
import { splashStyle } from "./splashTimeline";

/** 핀 몸체 윤곽 (원본 pin-body) */
const PIN = "M622 414 C508 414 423 492 423 596 C423 696 525 776 624 912 C718 778 819 695 819 596 C819 492 736 414 622 414 Z";
/** 얼굴(크림색) 영역: 아래쪽 연두 부분을 남기고 덮음 */
const FACE = "M622 414 C508 414 423 492 423 596 C423 686 505 763 622 763 C739 763 819 686 819 596 C819 492 736 414 622 414 Z";
const SPROUT =
  "M705 423 L734 366 C664 358 600 310 600 273 C600 235 640 229 677 251 C721 275 744 320 750 349 C798 315 859 304 895 326 C947 358 917 396 874 410 C831 425 794 411 768 397 L745 443 Z";

/**
 * 스플래시 한 번 재생분: 로고(부위별 레이어) + 서비스명 · 슬로건.
 * 부모를 꽉 채우며, 마운트되는 순간 CSS 애니메이션이 시작됩니다(다시 재생하려면 key를 바꿈).
 * 그리는 순서는 원본 SVG와 같습니다: 바닥 링 → 마스코트(새싹 → 몸체 → 얼굴) → 강조선.
 */
export function SplashArt({ speed = 1, exit = true, ref }: { speed?: number; exit?: boolean; ref?: Ref<HTMLDivElement> }) {
  return (
    <div ref={ref} className={cn("splash-player", exit && "splash-exit")} style={splashStyle(speed) as CSSProperties}>
      <div className="splash-stage">
        <SplashGroup className="splash-shadow-in">
          <SplashGroup className="splash-shadow-out">
            <SplashLayer className="splash-shadow">
              <ellipse cx="624" cy="935" rx="118" ry="20" className="fill-ink/12" />
            </SplashLayer>
          </SplashGroup>
        </SplashGroup>

        <PinDropRipple />

        <SplashGroup className="splash-appear">
          <SplashGroup className="splash-hop">
            <SplashGroup className="splash-squash">
              <SplashGroup className="splash-impact">
                <SplashGroup className="splash-sprout-sway">
                  <SplashLayer className="splash-sprout-wobble">
                    <path
                      d={SPROUT}
                      strokeWidth="35"
                      strokeLinejoin="round"
                      strokeLinecap="round"
                      className="fill-logo-leaf stroke-logo-lime"
                    />
                  </SplashLayer>
                </SplashGroup>
                <SplashLayer>
                  <path d={PIN} className="fill-logo-belly" />
                  <path d={FACE} className="fill-logo-face" />
                  <path d={PIN} fill="none" strokeWidth="44" strokeLinejoin="round" className="stroke-logo-lime" />
                </SplashLayer>
                <SplashLayer className="splash-eyes">
                  <circle cx="542" cy="589" r="22" className="fill-logo-brown" />
                  <circle cx="705" cy="589" r="22" className="fill-logo-brown" />
                </SplashLayer>
                <SplashLayer>
                  <path
                    d="M582 619 C591 636 615 633 624 610 C631 633 656 636 666 619"
                    fill="none"
                    strokeWidth="16"
                    strokeLinecap="round"
                    strokeLinejoin="round"
                    className="stroke-logo-brown"
                  />
                </SplashLayer>
              </SplashGroup>
            </SplashGroup>
          </SplashGroup>
        </SplashGroup>

        <SplashLayer className="splash-ray-1">
          <path d="M345 433 L390 443" fill="none" strokeWidth="49" strokeLinecap="round" className="stroke-logo-lime" />
        </SplashLayer>
        <SplashLayer className="splash-ray-2">
          <path d="M391 342 L432 376" fill="none" strokeWidth="49" strokeLinecap="round" className="stroke-logo-lime" />
        </SplashLayer>
        <SplashLayer className="splash-ray-3">
          <path d="M482 285 L503 335" fill="none" strokeWidth="49" strokeLinecap="round" className="stroke-logo-lime" />
        </SplashLayer>
      </div>

      {/* 워드마크: 피드 헤더와 같은 ‘찜콩’ + 연두 점 */}
      <p
        className={cn(
          "splash-title",
          "mt-5 flex items-end text-[clamp(30px,8.5vw,38px)] leading-none font-black tracking-[-0.07em] text-ink",
        )}
      >
        찜콩
        <span className="mb-[0.12em] ml-[3px] size-[7px] rounded-full bg-primary" aria-hidden />
      </p>
      <p className={cn("splash-slogan", "mt-3 text-[15px] font-medium text-ink-sub")}>마음에 드는 장소를 콩!</p>
    </div>
  );
}
