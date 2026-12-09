/**
 * 마우스로 끌어서 가로 스크롤하는 칩 줄의 계산 (#605). React를 쓰지 않는 순수 함수라 바로 옆에 테스트가 있습니다.
 * 속도 단위는 px/ms, 시간은 ms입니다.
 */

/** 이만큼(px) 움직여야 끌기로 봅니다. 그보다 적게 움직이고 놓으면 그냥 클릭(칩 선택)입니다 */
export const DRAG_THRESHOLD = 5;

/** 놓을 때 속도는 최근 이 시간 안의 움직임으로 잽니다 */
const VELOCITY_WINDOW = 100;
/** 마지막 움직임 뒤 이만큼 멈췄다가 놓으면 미끄러지지 않습니다 (멈춰서 놓은 것) */
const STILL_BEFORE_RELEASE = 50;
/** 너무 세게 튕겨도 이 속도까지만 */
const MAX_VELOCITY = 4;
/** 1ms마다 남는 속도 비율. 60fps 한 프레임(16ms)에 약 8%씩 줄어듭니다 */
const FRICTION_PER_MS = 0.995;
/** 이 속도보다 느려지면 멈춥니다 */
const MIN_VELOCITY = 0.02;

export interface PointerSample {
  /** 이벤트 시각(ms) */
  t: number;
  /** 포인터 x 좌표(px) */
  x: number;
}

/** 속도 계산에 쓸 최근 움직임만 남깁니다 (끄는 동안 기록이 끝없이 늘지 않게) */
export function recentSamples(samples: PointerSample[], now: number): PointerSample[] {
  return samples.filter((s) => s.t >= now - VELOCITY_WINDOW);
}

/**
 * 놓는 순간 포인터의 속도(px/ms, 오른쪽이 +). 최근 움직임의 처음과 끝으로 잽니다.
 * 기록이 하나뿐이거나, 마지막으로 움직인 뒤 잠깐 멈췄다가 놓았으면 0입니다.
 */
export function releaseVelocity(samples: PointerSample[], now: number): number {
  const recent = recentSamples(samples, now);
  if (recent.length < 2) return 0;
  const first = recent[0];
  const last = recent[recent.length - 1];
  if (now - last.t > STILL_BEFORE_RELEASE || last.t === first.t) return 0;
  const v = (last.x - first.x) / (last.t - first.t);
  return Math.max(-MAX_VELOCITY, Math.min(MAX_VELOCITY, v));
}

/**
 * 관성 한 프레임: dt(ms) 동안 마찰로 줄어든 속도와 그동안 움직일 거리.
 * done이면 거의 멈춘 것이라 더 움직이지 않습니다.
 */
export function inertiaStep(velocity: number, dt: number): { distance: number; velocity: number; done: boolean } {
  const next = velocity * Math.pow(FRICTION_PER_MS, dt);
  if (Math.abs(next) < MIN_VELOCITY) return { distance: 0, velocity: 0, done: true };
  return { distance: ((velocity + next) / 2) * dt, velocity: next, done: false };
}
