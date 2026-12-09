/**
 * iOS · iPadOS에서만 viewport에 maximum-scale=1을 붙이는 인라인 스크립트 (#607).
 * - iOS 브라우저(WebKit)는 글자가 16px보다 작은 입력칸을 누르면 확대하고, 입력이 끝나도 되돌리지 않습니다.
 *   maximum-scale=1이면 이 자동 확대가 없어지고, 핀치 확대는 iOS 10부터 이 값과 관계없이 그대로 됩니다.
 * - 안드로이드는 이 값이 핀치 확대까지 막고(접근성 위반), 입력칸 자동 확대도 원래 없어서 넣지 않습니다.
 *   그래서 모든 기기에 같은 값을 넣는 `export const viewport`가 아니라 스크립트로 넣습니다.
 * - iPhone · iPod · iPad는 user agent로, iPadOS(데스크톱 사이트 요청이 기본이라 Mac으로 보임)는 터치 지점 수로 구분합니다.
 * - 이미 maximum-scale이 있으면 그대로 둡니다.
 */
export const IOS_VIEWPORT_SCRIPT =
  "(function(){try{" +
  "var n=navigator,u=n.userAgent;" +
  "if(!/iP(?:hone|od|ad)/.test(u)&&!(/Macintosh/.test(u)&&n.maxTouchPoints>1))return;" +
  'var m=document.querySelector(\'meta[name="viewport"]\');' +
  'if(!m)return;var c=m.getAttribute("content")||"";' +
  "if(/maximum-scale/.test(c))return;" +
  'm.setAttribute("content",c+", maximum-scale=1")' +
  "}catch(e){}})()";
