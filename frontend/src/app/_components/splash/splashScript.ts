/** 이 탭(브라우저 세션)에서 이미 스플래시를 재생했는지. 탭을 닫으면 사라집니다 */
export const SPLASH_SEEN_KEY = "pickong:splash-seen";

/**
 * 첫 화면을 그리기 전에 동기로 실행하는 인라인 스크립트 (Next 가이드: preventing-flash-before-hydration).
 * 재생할 때만 <html data-splash="play">를 붙이고, CSS는 이 속성이 있을 때만 스플래시를 보여 줍니다.
 * - 이 탭에서 이미 재생했으면(새로고침 · 로그인 후 돌아옴) 생략
 * - 관리자 화면(/admin)과 개발용 미리보기(/dev, 운영에는 없음)는 생략
 * - sessionStorage를 쓸 수 없으면 생략 (새로고침마다 반복되지 않게)
 * - allowForce(개발 환경)면 주소에 ?splash가 있을 때 위 조건과 관계없이 재생
 * 재생을 시작할 때 바로 기록하므로, 재생 중에 새로고침해도 다시 나오지 않습니다.
 */
export function splashScript({ allowForce }: { allowForce: boolean }): string {
  const force = allowForce ? "/[?&]splash(?:[=&]|$)/.test(location.search)" : "false";
  return (
    "(function(){try{" +
    `var f=${force},p=location.pathname,k=${JSON.stringify(SPLASH_SEEN_KEY)};` +
    'if(!f&&/^\\/(?:admin|dev)(?:\\/|$)/.test(p))return;' +
    "if(!f&&sessionStorage.getItem(k))return;" +
    'sessionStorage.setItem(k,"1");' +
    'document.documentElement.setAttribute("data-splash","play")' +
    "}catch(e){}})()"
  );
}
