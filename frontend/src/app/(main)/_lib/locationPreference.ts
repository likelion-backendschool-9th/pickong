/**
 * '지도를 열 때 내 위치로 이동' (#482, 설정 > 위치 권한). 이 기기(브라우저)에만 저장하고 서버에는 보내지 않습니다.
 * 켜 두면(기본) 이번 탭에서 지도를 처음 열 때 위치를 읽고, 끄면 지도의 '내 위치' 버튼을 누를 때만 읽습니다.
 * 저장소를 쓸 수 없는 환경(사생활 보호 모드 등)에서는 기본값(켬)으로 동작합니다.
 */
const KEY = "pickong:map-auto-locate";

const listeners = new Set<() => void>();

export function readAutoLocate(): boolean {
  try {
    return localStorage.getItem(KEY) !== "0";
  } catch {
    return true;
  }
}

export function writeAutoLocate(on: boolean): void {
  try {
    if (on) localStorage.removeItem(KEY);
    else localStorage.setItem(KEY, "0");
  } catch {
    // 저장하지 못해도 화면은 이번 값으로 그대로 둠
  }
  listeners.forEach((listener) => listener());
}

/** useSyncExternalStore용: 같은 탭의 쓰기와 다른 탭의 storage 이벤트를 구독 */
export function subscribeAutoLocate(listener: () => void): () => void {
  listeners.add(listener);
  if (typeof window !== "undefined") window.addEventListener("storage", listener);
  return () => {
    listeners.delete(listener);
    if (typeof window !== "undefined") window.removeEventListener("storage", listener);
  };
}

/** 서버 렌더에서는 기본값 */
export const getServerAutoLocate = (): boolean => true;
