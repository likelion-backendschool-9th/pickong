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
  /** 이 버전에 지금 동의한 회원 수. 철회한 동의는 빼고, 탈퇴한 회원도 뺌. 버전 이력 표에만 쓰고 미동의 계산에는 쓰지 않음 */
  agreed: number;
}

export interface TermsTypeOverview {
  type: TermsType;
  versions: TermsVersion[];
  /**
   * 지금 서비스를 이용할 수 있는 유효한 동의가 있는 회원 수. 백엔드의 동의 유효 규칙(TermsHistory.accepts)과 같은 기준으로 셈
   * 가장 최근에 시행된 재동의 필요 버전과 그 이후 버전 중 하나에 동의했으면 유효하고, 재동의 필요 버전이 없으면 모든 동의가 유효함
   * 철회한 동의와 탈퇴한 회원은 뺌. 현재 버전의 agreed 이상이고 members 이하
   * 백엔드가 아직 이 필드를 주지 않으면 빠질 수 있다. 빠진 값은 동의 0명과 다르다
   */
  validAgreed?: number;
}

/**
 * 약관 현황 응답 계약 (#468, 백엔드 연결 전). 원본은 terms, user_terms_agreements
 * GET /admin/terms
 * - members 는 탈퇴하지 않은 회원 수
 * - versions 는 종류마다 시행일이 오래된 순. 시행 중인 버전은 시행일이 generatedAt 이전인 것 중 가장 늦은 것
 * - 한 회원이 이전 버전과 새 버전에 모두 동의해 둘 수 있어 versions 의 agreed 를 더하지 않음.
 *   미동의 회원은 members - validAgreed 로 화면이 계산. 재동의가 필요 없는 새 버전(문구 정리)이 나와도
 *   이전 버전에 동의한 회원이 미동의로 잡히지 않도록 현재 버전의 agreed 가 아니라 validAgreed 를 씀
 * - validAgreed 가 없으면 동의 0명으로 보이지 않고, 집계할 수 없다고 보여 준다
 * - 약관 문구는 관리자 화면에서 바꾸지 않음. 동의 이력을 보존하려고 새 버전을 DB에 넣어서 바꿈
 */
export interface TermsOverview {
  generatedAt: string;
  members: number;
  types: TermsTypeOverview[];
}

export const useTermsOverview = () =>
  useQuery({
    queryKey: ["admin", "terms"],
    queryFn: () => http.get<TermsOverview>("/admin/terms"),
    retry: false,
  });
