import { NextResponse, type NextRequest } from "next/server";
import { mockOnlyApi } from "./shared/config/mockOnlyApi";

/**
 * Mixed·Real에서 Mock으로 넘기면 안 되는 경로.
 * 계좌·수익은 백엔드에 없고, summary는 환불·정산 건수가 Mock 전용입니다.
 * 응답으로 끊어서 Cookie·Authorization·CSRF가 Mock에 닿지 않고 Set-Cookie도 없습니다.
 */
const BLOCKED_WHEN_NOT_MOCK = new Set([
  "/api/v1/me/creator/account",
  "/api/v1/me/creator/earnings",
  "/api/v1/admin/summary",
]);

// GET and POST share /places; Next rewrites alone cannot select by HTTP method.
export function proxy(request: NextRequest) {
  const path = request.nextUrl.pathname;
  if (BLOCKED_WHEN_NOT_MOCK.has(path) && !mockOnlyApi()) {
    return NextResponse.json(
      { status: 404, code: "NOT_FOUND", message: "아직 연결되지 않은 기능이에요." },
      { status: 404, headers: { "cache-control": "no-store" } },
    );
  }
  const backend = process.env.BACKEND_URL;
  const mapRead = request.method === "GET" &&
    (path === "/api/v1/places" || /^\/api\/v1\/places\/[\da-f]{8}-(?:[\da-f]{4}-){3}[\da-f]{12}$/i.test(path));
  const savedPlaces = path === "/api/v1/saved-places" && ["GET", "POST", "PATCH", "DELETE"].includes(request.method);
  if (process.env.MEMBER_MAP_BACKEND !== "1" || !backend || (!mapRead && !savedPlaces)) {
    return NextResponse.next();
  }
  const target = new URL(path, backend);
  target.search = request.nextUrl.search;
  return NextResponse.rewrite(target);
}

export const config = {
  matcher: [
    "/api/v1/places",
    "/api/v1/places/:placeId",
    "/api/v1/saved-places",
    "/api/v1/me/creator/account",
    "/api/v1/me/creator/earnings",
    "/api/v1/admin/summary",
  ],
};
