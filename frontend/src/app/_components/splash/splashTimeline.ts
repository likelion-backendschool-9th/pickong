/**
 * 스플래시 타이밍(ms). 움직임을 다듬을 때는 이 파일만 고칩니다.
 * 값은 CSS 변수(--sp-*)로 넘어가고, 각 keyframe 안의 비율(예: 점프 구간의 앞 20%는 웅크림)은 splash.module.css에 있습니다.
 *
 *   0 ─ 등장 ─ 300 ─ 웅크림 · 점프 ─ 700(착지) ─ 찜콩! 링 · 파동 · 강조선 ─ 950 ─ 글자 · 새싹 흔들림 · 깜빡임 ─ 1500 ─ 사라짐 ─ 1800
 */
export const SPLASH_TIMING = {
  appearAt: 0,
  appearMs: 300,
  /** 웅크림(구간의 앞 20%) → 위로 → 꼭대기(75%) → 떨어져 landAt에 착지 */
  jumpAt: 300,
  landAt: 700,
  /** 착지 후 눌렸다가 돌아오는 시간 */
  impactMs: 280,
  /** 그림자가 링에 자리를 내주며 사라지는 시간 (착지부터) */
  shadowOutMs: 160,
  /** 바닥 링: 안쪽 링이 먼저, 바깥 링이 ringStaggerMs 뒤 */
  ringDelayMs: 0,
  ringStaggerMs: 50,
  ringMs: 300,
  /** 퍼져 나가며 사라지는 코랄 파동 2개 */
  rippleDelayMs: 30,
  rippleStaggerMs: 130,
  rippleMs: 520,
  /** 강조선 3개 (아래 → 위 순서) */
  rayDelayMs: 40,
  rayStaggerMs: 50,
  rayMs: 260,
  /** 착지 뒤 새싹이 관성으로 흔들리다 멈추는 시간 */
  wobbleMs: 650,
  blinkAt: 1180,
  blinkMs: 150,
  /** 워드마크 '찜콩' → 슬로건 */
  titleAt: 950,
  sloganAt: 1060,
  textMs: 320,
  exitAt: 1500,
  exitMs: 300,
} as const;

/** 움직임 강도. scale은 배율, hop은 무대 높이 대비 위로 뜨는 비율 */
export const SPLASH_MOTION = {
  hop: "-11%",
  /** 점프 직전 웅크림 */
  preSquash: [1.07, 0.9],
  /** 뛰어오르거나 떨어질 때 늘어남 */
  stretch: [0.94, 1.08],
  /** 착지 순간 눌림 → 반동 */
  impact: [1.14, 0.82],
  rebound: [0.97, 1.04],
  /** 새싹: 점프 중 뒤처짐 · 착지 직후 앞으로 휘청임 (도) */
  sproutLag: 9,
  sproutWhip: 12,
  rippleScale: 1.6,
  textRise: "8px",
} as const;

type Timing = { readonly [K in keyof typeof SPLASH_TIMING]: number };

/** 재생이 끝나는 시점(사라짐 완료) */
export function splashTotalMs(timing: Timing = SPLASH_TIMING, speed = 1): number {
  return (timing.exitAt + timing.exitMs) / speed;
}

/**
 * 타이밍 · 강도를 CSS 변수로. speed가 0.5면 모든 시간이 2배(개발용 느리게 보기).
 */
/** style 속성에 그대로 넣는 CSS 변수 묶음 */
export type SplashVars = Record<`--sp-${string}`, string | number>;

export function splashStyle(speed = 1, timing: Timing = SPLASH_TIMING, motion = SPLASH_MOTION): SplashVars {
  const t = timing;
  const ms = (value: number) => `${Math.round(value / speed)}ms`;
  const ringAt = t.landAt + t.ringDelayMs;
  const rippleAt = t.landAt + t.rippleDelayMs;
  const rayAt = t.landAt + t.rayDelayMs;
  return {
    "--sp-appear-at": ms(t.appearAt),
    "--sp-appear-dur": ms(t.appearMs),
    "--sp-jump-at": ms(t.jumpAt),
    "--sp-jump-dur": ms(t.landAt - t.jumpAt),
    "--sp-land-at": ms(t.landAt),
    "--sp-impact-dur": ms(t.impactMs),
    "--sp-shadow-out-dur": ms(t.shadowOutMs),
    "--sp-ring-inner-at": ms(ringAt),
    "--sp-ring-outer-at": ms(ringAt + t.ringStaggerMs),
    "--sp-ring-dur": ms(t.ringMs),
    "--sp-ripple-1-at": ms(rippleAt),
    "--sp-ripple-2-at": ms(rippleAt + t.rippleStaggerMs),
    "--sp-ripple-dur": ms(t.rippleMs),
    "--sp-ray-1-at": ms(rayAt),
    "--sp-ray-2-at": ms(rayAt + t.rayStaggerMs),
    "--sp-ray-3-at": ms(rayAt + t.rayStaggerMs * 2),
    "--sp-ray-dur": ms(t.rayMs),
    "--sp-wobble-dur": ms(t.wobbleMs),
    "--sp-blink-at": ms(t.blinkAt),
    "--sp-blink-dur": ms(t.blinkMs),
    "--sp-title-at": ms(t.titleAt),
    "--sp-slogan-at": ms(t.sloganAt),
    "--sp-text-dur": ms(t.textMs),
    "--sp-exit-at": ms(t.exitAt),
    "--sp-exit-dur": ms(t.exitMs),
    "--sp-hop": motion.hop,
    "--sp-pre-x": motion.preSquash[0],
    "--sp-pre-y": motion.preSquash[1],
    "--sp-stretch-x": motion.stretch[0],
    "--sp-stretch-y": motion.stretch[1],
    "--sp-impact-x": motion.impact[0],
    "--sp-impact-y": motion.impact[1],
    "--sp-rebound-x": motion.rebound[0],
    "--sp-rebound-y": motion.rebound[1],
    "--sp-sprout-lag": `${motion.sproutLag}deg`,
    "--sp-sprout-whip": `${motion.sproutWhip}deg`,
    "--sp-ripple-scale": motion.rippleScale,
    "--sp-text-rise": motion.textRise,
  };
}
