import type { Route } from "../router.ts";
import { requireAdmin } from "./adminAuth.ts";

/** 약관 현황 mock (#468). 약관 버전은 백엔드 시드(V2)와 같은 값 */
const MEMBERS = 1248;

const version = (v: string, effectiveAt: string, required: boolean, agreed: number, path: string, title: string, requiresReconsent = false) =>
  ({ version: v, title, effectiveAt, required, requiresReconsent, contentUrl: `/terms/${path}`, agreed });

export function overview(now = Date.now()) {
  return {
    generatedAt: new Date(now).toISOString(),
    members: MEMBERS,
    types: [
      {
        type: "SERVICE",
        // 1.1은 재동의가 필요 없는 문구 정리라 1.0이나 1.1 중 하나에만 동의해도 유효함
        validAgreed: 1210,
        versions: [
          version("1.0", "2026-11-01T00:00:00+09:00", true, 1204, "service", "서비스 이용약관"),
          version("1.1", "2026-11-25T00:00:00+09:00", true, 1187, "service", "서비스 이용약관"),
          version("1.2", "2027-01-05T00:00:00+09:00", true, 0, "service", "서비스 이용약관", true),
        ],
      },
      { type: "PRIVACY", validAgreed: 1231, versions: [version("1.0", "2026-11-01T00:00:00+09:00", true, 1231, "privacy", "개인정보 수집 및 이용")] },
      { type: "MARKETING", validAgreed: 416, versions: [version("1.0", "2026-11-01T00:00:00+09:00", false, 416, "marketing", "마케팅 정보 수신")] },
    ],
  };
}

const routes: Route[] = [{ method: "GET", path: "/api/v1/admin/terms", handler: () => overview() }];

export const adminTermsRoutes: Route[] = routes.map(requireAdmin);
