/** 켜 둔 탭으로 돌아왔을 때 다시 등록하는 간격 (하루) */
export const RESYNC_INTERVAL_MS = 24 * 60 * 60 * 1000;

/**
 * 마지막으로 등록한 뒤 하루가 지났으면 다시 등록합니다(순수 함수).
 * 서버는 마지막 사용이 15일 지난 기기를 지우므로, 탭을 며칠씩 켜 둔 채 써도 하루에 한 번은 마지막 사용을 갱신합니다.
 */
export function shouldResync(lastSyncMs: number, nowMs: number): boolean {
  return nowMs - lastSyncMs >= RESYNC_INTERVAL_MS;
}
