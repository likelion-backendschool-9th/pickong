import { deviceName, getPushToken, pushPermission, pushSupport, requestPushPermission } from "@/shared/push";
import { deviceApi } from "./deviceApi";
import { forgetThisDevice, isPushOptedOut, rememberThisDevice, setPushOptedOut, thisDeviceId } from "./thisDevice";

async function registerToken(): Promise<string> {
  const id = await deviceApi.register(await getPushToken(), deviceName(navigator.userAgent));
  rememberThisDevice(id);
  return id;
}

/**
 * '이 기기에서 알림 받기'를 눌렀을 때: 권한을 묻고(버튼 클릭 안에서 불러야 iOS가 물어봄) 허용하면 등록합니다.
 * @returns 등록한 기기 id. 권한을 거절했으면 null
 */
export async function enablePushOnThisDevice(): Promise<string | null> {
  const permission = pushPermission() === "granted" ? "granted" : await requestPushPermission();
  if (permission !== "granted") return null;
  setPushOptedOut(false);
  return registerToken();
}

/**
 * 앱을 열 때 · 설정 화면의 카드가 열릴 때 · 사이트 설정에서 허용으로 바꿨을 때: 이미 허용한 브라우저면 조용히 다시 등록합니다.
 * FCM 토큰이 바뀌었거나 다른 계정으로 로그인했어도 서버가 토큰 기준으로 맞춥니다. 권한을 새로 묻지 않고, 실패해도 화면에 알리지 않습니다.
 * 기기 목록에서 이 브라우저를 뺐으면(권한은 남아 있어도) 다시 등록하지 않습니다.
 * @returns 지금 등록돼 있으면 true
 */
export async function syncPushDevice(): Promise<boolean> {
  if (pushSupport() !== "supported" || pushPermission() !== "granted" || isPushOptedOut()) return false;
  try {
    await registerToken();
    return true;
  } catch {
    return false; // 다음에 앱을 열 때 다시 시도
  }
}

/** 로그아웃 직전: 이 브라우저로 더는 푸시가 오지 않게 등록을 해제합니다. 실패해도 로그아웃은 계속합니다 */
export async function unregisterThisDevice(): Promise<void> {
  const id = thisDeviceId();
  if (!id) return;
  forgetThisDevice();
  try {
    await deviceApi.remove(id);
  } catch {
    /* 이미 지워졌거나 세션이 만료됨 */
  }
}

/** 기기 목록에서 이 브라우저를 뺀 뒤: 기억한 등록 id를 지우고, 앱을 열 때 자동으로 다시 등록하지 않게 합니다 */
export function optOutThisDevice() {
  forgetThisDevice();
  setPushOptedOut(true);
}
