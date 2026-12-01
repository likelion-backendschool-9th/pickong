/**
 * 계좌·수익처럼 백엔드에 없는 기능을 Mock에서만 열지 판별합니다.
 * 서버의 API_BASE_URL·BACKEND_URL만 읽습니다. 클라이언트 컴포넌트에서 import하지 않습니다.
 *
 * Mock-only는 공식 Mock 포트 4000이고 BACKEND_URL이 없을 때입니다.
 * Mixed(BACKEND_URL)와 그 밖의 API 목적지(8080, HTTPS, 다른 포트, 잘못된 주소)는 Mock 전용 기능을 열지 않습니다.
 * 포트를 바꾼 Mock과 실제 백엔드는 주소만으로 구분할 수 없어, 4000이 아니면 Mock 기능을 열지 않습니다.
 */
export function mockOnlyApi(): boolean {
  if (process.env.BACKEND_URL?.trim()) return false;
  const base = (process.env.API_BASE_URL ?? "http://localhost:4000").trim();
  try {
    return new URL(base).port === "4000";
  } catch {
    return false;
  }
}
