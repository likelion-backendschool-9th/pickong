import { NextResponse, type NextRequest } from "next/server";

// GET and POST share /places; Next rewrites alone cannot select by HTTP method.
// 회원 지도 조회만 고릅니다. 저장 장소(/saved-places, 사진 포함)는 BACKEND_URL만 정하면 next.config의 BACKEND_PATHS로 갑니다 (#301).
export function proxy(request: NextRequest) {
  const backend = process.env.BACKEND_URL;
  const path = request.nextUrl.pathname;
  const mapRead = request.method === "GET" &&
    (path === "/api/v1/places" || /^\/api\/v1\/places\/[\da-f]{8}-(?:[\da-f]{4}-){3}[\da-f]{12}$/i.test(path));
  if (process.env.MEMBER_MAP_BACKEND !== "1" || !backend || !mapRead) {
    return NextResponse.next();
  }
  const target = new URL(path, backend);
  target.search = request.nextUrl.search;
  return NextResponse.rewrite(target);
}

export const config = { matcher: ["/api/v1/places", "/api/v1/places/:placeId"] };
