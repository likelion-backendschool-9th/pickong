/**
 * 이 브라우저가 등록한 기기 id. 서버는 어느 기기가 요청했는지 모르므로 프론트가 기억해
 * 기기 목록의 '이 기기' 표시와 로그아웃 때 등록 해제에 씁니다(common 5.21).
 * 개인 정보 보호 모드 등에서 저장소를 쓸 수 없으면 기억하지 못할 뿐 다른 동작은 그대로입니다.
 */
const KEY = "pickong.pushDeviceId";

export function thisDeviceId(): string | null {
  try {
    return localStorage.getItem(KEY);
  } catch {
    return null;
  }
}

export function rememberThisDevice(id: string) {
  try {
    localStorage.setItem(KEY, id);
  } catch {
    /* 기억하지 못해도 등록은 됨 */
  }
}

export function forgetThisDevice() {
  try {
    localStorage.removeItem(KEY);
  } catch {
    /* 없으면 그대로 */
  }
}

/**
 * 사용자가 기기 목록에서 이 브라우저를 뺐다는 표시. 알림 권한은 브라우저에 남아 있으므로,
 * 이 표시가 있으면 앱을 열 때 자동으로 다시 등록하지 않습니다. '이 기기' 카드에서 다시 켜면 지웁니다.
 */
const OPT_OUT_KEY = "pickong.pushOptedOut";

export function isPushOptedOut(): boolean {
  try {
    return localStorage.getItem(OPT_OUT_KEY) === "1";
  } catch {
    return false;
  }
}

export function setPushOptedOut(optedOut: boolean) {
  try {
    if (optedOut) localStorage.setItem(OPT_OUT_KEY, "1");
    else localStorage.removeItem(OPT_OUT_KEY);
  } catch {
    /* 저장소를 쓸 수 없으면 기억하지 못함 */
  }
}
