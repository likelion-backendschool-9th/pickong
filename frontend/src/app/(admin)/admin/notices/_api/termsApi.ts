import { useQuery } from "@tanstack/react-query";
import { http } from "@/shared/api/http";

export type TermsType = "SERVICE" | "PRIVACY" | "MARKETING";

export interface TermsVersion {
  version: string;
  title: string;
  /** 이 시각부터 시행. 지금보다 뒤면 시행 예정 */
  effectiveAt: string;
  required: boolean;
  /** true면 이 버전이 시행될 때 기존 회원에게 다시 동의를 받음 */
  requiresReconsent: boolean;
  /** 회원 앱의 약관 화면 경로(/terms/service 등) */
  contentUrl: string;
  /** 이 버전에 지금 동의한 회원 수. 철회한 동의는 빼고, 탈퇴한 회원도 뺌 */
  agreed: number;
}

/**
 * 약관 현황 응답 계약 (#468, 백엔드 연결 전). 원본은 terms, user_terms_agreements
 * GET /admin/terms
 * - members 는 탈퇴하지 않은 회원 수
 * - versions 는 종류마다 시행일이 오래된 순. 시행 중인 버전은 시행일이 generatedAt 이전인 것 중 가장 늦은 것
 * - 한 회원이 이전 버전과 새 버전에 모두 동의해 둘 수 있어 versions 의 agreed 를 더하지 않음.
 *   현재 버전에 동의하지 않은 회원은 members - agreed 로 화면이 계산
 * - 약관 문구는 관리자 화면에서 바꾸지 않음. 동의 이력을 보존하려고 새 버전을 DB에 넣어서 바꿈
 */
export interface TermsOverview {
  generatedAt: string;
  members: number;
  types: { type: TermsType; versions: TermsVersion[] }[];
}

export const useTermsOverview = () =>
  useQuery({
    queryKey: ["admin", "terms"],
    queryFn: () => http.get<TermsOverview>("/admin/terms"),
    retry: false,
  });
