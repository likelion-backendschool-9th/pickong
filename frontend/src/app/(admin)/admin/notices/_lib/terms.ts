import type { TermsOverview, TermsType, TermsTypeOverview, TermsVersion } from "../_api/termsApi";

/** 약관 현황 계산. 서버 숫자를 다시 만들지 않고 시행 상태와 비율만 다룸 */

export const TYPE_LABEL: Record<TermsType, string> = {
  SERVICE: "서비스 이용약관",
  PRIVACY: "개인정보 수집 및 이용",
  MARKETING: "마케팅 정보 수신",
};

/** 회원 앱의 약관 경로 */
export const TERMS_SLUG: Record<TermsType, "service" | "privacy" | "marketing"> = {
  SERVICE: "service",
  PRIVACY: "privacy",
  MARKETING: "marketing",
};

export type VersionState = "CURRENT" | "UPCOMING" | "PAST";

/** 소수 첫째 자리까지의 백분율. 나눌 값이 없으면 null */
export const rate = (part: number, whole: number) => (whole > 0 ? Math.round((part / whole) * 1000) / 10 : null);

export const formatRate = (value: number | null) => (value === null ? "-" : `${value}%`);

/** 시행일 이후 가장 늦은 버전이 시행 중, 아직 시행일 전이면 시행 예정, 나머지는 이전 버전 */
export function versionStates(versions: TermsVersion[], now: string): VersionState[] {
  const time = Date.parse(now);
  let current = -1;
  versions.forEach((v, i) => {
    if (Date.parse(v.effectiveAt) <= time && (current < 0 || Date.parse(v.effectiveAt) >= Date.parse(versions[current].effectiveAt))) current = i;
  });
  return versions.map((v, i) => (i === current ? "CURRENT" : Date.parse(v.effectiveAt) > time ? "UPCOMING" : "PAST"));
}

/** 시행 예정까지 남은 날 수. 오늘 시행이면 0 */
export const daysUntil = (at: string, now: string) => Math.max(0, Math.ceil((Date.parse(at) - Date.parse(now)) / 86_400_000));

/**
 * 종류 하나의 현재 상태. 시행 중인 버전이 없으면 current 가 null.
 * 동의 수는 서버가 센 유효한 동의(validAgreed) 기준이다.
 * 시행 중인데 그 수가 없으면 agreed 는 null 이고, 동의 0명으로 세지 않는다.
 */
export function typeSummary({ versions, validAgreed }: Pick<TermsTypeOverview, "versions" | "validAgreed">, members: number, now: string) {
  const states = versionStates(versions, now);
  const current = versions[states.indexOf("CURRENT")] ?? null;
  const upcoming = versions.filter((_, i) => states[i] === "UPCOMING").sort((a, b) => Date.parse(a.effectiveAt) - Date.parse(b.effectiveAt))[0] ?? null;
  const counted = typeof validAgreed === "number" && Number.isFinite(validAgreed);
  const agreed = !current ? 0 : counted ? validAgreed : null;
  return { states, current, upcoming, agreed, notAgreed: agreed === null ? null : Math.max(0, members - agreed), agreeRate: agreed === null ? null : rate(agreed, members) };
}

/** 서버 숫자끼리 맞지 않는 곳. 비어 있으면 일치 */
export function verifyTerms(overview: TermsOverview): string[] {
  const failures: string[] = [];
  for (const { type, versions, validAgreed } of overview.types) {
    const label = TYPE_LABEL[type];
    const counted = typeof validAgreed === "number" && Number.isFinite(validAgreed);
    if (versions.some((v) => v.agreed < 0 || v.agreed > overview.members) || (counted && (validAgreed < 0 || validAgreed > overview.members))) failures.push(`${label}의 동의 회원 수가 가입 회원보다 많음`);
    const states = versionStates(versions, overview.generatedAt);
    const current = versions[states.indexOf("CURRENT")];
    if (current && counted && validAgreed < current.agreed) failures.push(`${label}의 유효한 동의가 현재 버전 동의보다 적음`);
    if (new Set(versions.map((v) => v.version)).size !== versions.length) failures.push(`${label}의 버전이 겹침`);
    if (versions.some((v, i) => i > 0 && Date.parse(v.effectiveAt) < Date.parse(versions[i - 1].effectiveAt))) failures.push(`${label}의 버전이 시행일 순서가 아님`);
    if (!current) failures.push(`${label}에 시행 중인 버전이 없음`);
  }
  return failures;
}
