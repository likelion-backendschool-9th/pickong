import { SplashLayer } from "./SplashLayer";

/**
 * 찜콩! 핀이 꽂힌 자리에서 퍼지는 코랄 링과 파동.
 * 바닥 링 두 개는 로고 원본 그대로 남고, 파동 두 개는 퍼지며 사라집니다.
 * 찜하기 버튼 등 두 번째 사용처가 생기면 shared/ui로 승격합니다 (frontend_blueprint 6장 승격 후보).
 */
export function PinDropRipple() {
  return (
    <>
      <SplashLayer className="splash-ripple-2">
        <ellipse cx="621" cy="950" rx="211" ry="84" fill="none" strokeWidth="12" className="stroke-logo-coral" />
      </SplashLayer>
      <SplashLayer className="splash-ripple-1">
        <ellipse cx="621" cy="950" rx="211" ry="84" fill="none" strokeWidth="16" className="stroke-logo-coral" />
      </SplashLayer>
      <SplashLayer className="splash-ring-outer">
        <path
          d="M494 878 C438 894 410 920 410 950 C410 998 504 1034 621 1034 C738 1034 832 998 832 950 C832 920 802 894 744 878"
          fill="none"
          strokeWidth="49"
          strokeLinecap="round"
          className="stroke-logo-coral"
        />
      </SplashLayer>
      <SplashLayer className="splash-ring-inner">
        <path d="M524 940 C565 977 679 977 721 940" fill="none" strokeWidth="37" strokeLinecap="round" className="stroke-logo-coral" />
      </SplashLayer>
    </>
  );
}
