import { http } from "@/shared/api/http";

/** 이 브라우저를 푸시 받을 기기로 등록 · 해제 (common 5.20). 목록 · 기기별 켬/끔은 설정 > 디바이스 관리 화면의 _api */
export const deviceApi = {
  /** 토큰 기준 한 행이라 여러 번 불러도 같은 기기. 다른 계정의 토큰이면 서버가 이 계정으로 옮김 */
  register: (token: string, name: string) =>
    http.post<{ id: string }>("/me/devices", { token, platform: "WEB", name }).then((d) => d.id),
  remove: (id: string) => http.delete<void>(`/me/devices/${id}`),
};
