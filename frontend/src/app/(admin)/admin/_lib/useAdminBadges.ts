import { useQuery } from "@tanstack/react-query";
import { usePlaceSubmissions } from "@/entities/place-submission";
import { http } from "@/shared/api/http";
import { routes } from "@/shared/config/routes";
import { useApiUsage } from "../_api/apiUsageApi";
import { apisOverThreshold } from "./apiUsage";
import { can, type AdminRole } from "./permissions";
import { useAdminStats, usePendingCreatorApplicationCount, type Report } from "../_api/adminApi";

/** 새로 들어온 일을 알 수 있게 다시 확인하는 간격 */
const REFRESH_MS = 60_000;

/** 처리 대기 신고. 신고 화면과 같은 캐시를 써서 처리하면 바로 줄어듦 */
export function usePendingReportCount() {
  return useQuery({
    queryKey: ["admin", "reports", "PENDING"],
    queryFn: () => http.get<Report[]>("/admin/reports", { query: { status: "PENDING" } }),
    refetchInterval: REFRESH_MS,
  }).data?.length;
}

/**
 * 메뉴 경로별 처리 대기 건수. 값을 모르면 넣지 않음(배지 없음).
 * 환불과 정산은 백엔드가 아직 없어 /admin/stats가 값을 줄 때만 나옴.
 * 역할로 열 수 없는 메뉴의 값은 묻지 않음 (서버가 403, #502)
 */
export function useAdminBadges(role?: AdminRole): Record<string, number | undefined> {
  const reports = usePendingReportCount();
  const { data: submissions } = usePlaceSubmissions();
  const creators = usePendingCreatorApplicationCount(can(role, "REVIEW_CREATORS"));
  const { data: stats } = useAdminStats(can(role, "VIEW_ANALYTICS"));
  const { data: usage } = useApiUsage(can(role, "VIEW_SYSTEM_STATUS"));
  return {
    [routes.adminReports()]: reports,
    [routes.adminPlaceSubmissions()]: submissions?.filter((item) => item.status === "PENDING").length,
    [routes.adminCreators()]: creators.data?.pendingCreatorApplications,
    [routes.adminRefunds()]: stats?.pendingRefunds,
    [routes.adminSettlements()]: stats?.scheduledSettlements,
    // 월 한도의 80%를 넘긴 유료 API 수
    [routes.adminStatus()]: usage ? apisOverThreshold(usage.apis).length : undefined,
  };
}
