/**
 * 기기 목록에 보일 이 브라우저의 이름(예: "Chrome · macOS"). 서버에 보내 기기를 구분하는 데만 씁니다.
 * userAgent만으로 정하는 순수 함수라 React를 쓰지 않습니다.
 */
export function deviceName(userAgent: string): string {
  const browser = browserOf(userAgent);
  const os = osOf(userAgent);
  if (browser && os) return `${browser} · ${os}`;
  return browser ?? os ?? "웹 브라우저";
}

function browserOf(ua: string): string | null {
  // 순서가 중요합니다: Edge · 삼성 인터넷 · 웨일 · Opera도 userAgent에 Chrome · Safari가 함께 들어 있습니다.
  if (/Edg(e|A|iOS)?\//.test(ua)) return "Edge";
  if (/SamsungBrowser\//.test(ua)) return "삼성 인터넷";
  if (/Whale\//.test(ua)) return "웨일";
  if (/OPR\/|Opera/.test(ua)) return "Opera";
  if (/Firefox\/|FxiOS\//.test(ua)) return "Firefox";
  if (/Chrome\/|CriOS\//.test(ua)) return "Chrome";
  if (/Safari\//.test(ua)) return "Safari";
  return null;
}

function osOf(ua: string): string | null {
  if (/iPhone/.test(ua)) return "iPhone";
  if (/iPad/.test(ua)) return "iPad";
  if (/Android/.test(ua)) return "Android";
  if (/Mac OS X|Macintosh/.test(ua)) return "macOS";
  if (/Windows/.test(ua)) return "Windows";
  if (/CrOS/.test(ua)) return "ChromeOS";
  if (/Linux/.test(ua)) return "Linux";
  return null;
}
