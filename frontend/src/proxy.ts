import { NextResponse, type NextRequest } from "next/server";

// GET and POST share /places; Next rewrites alone cannot select by HTTP method.
// - POST /places(내 장소 만들기, #312): BACKEND_URL만 정하면 백엔드로 (내 지도 저장과 같이 BACKEND_PATHS의 /saved-places와 짝)
// - 회원 지도 조회(GET /places, GET /places/{UUID}): BACKEND_URL + MEMBER_MAP_BACKEND=1일 때만 백엔드로
// 저장 장소(/saved-places, 사진 포함)는 BACKEND_URL만 정하면 next.config의 BACKEND_PATHS로 갑니다 (#301).
export function proxy(request: NextRequest) {
  const backend = process.env.BACKEND_URL;
  const path = request.nextUrl.pathname;
  const mapRead = request.method === "GET" &&
    (path === "/api/v1/places" || /^\/api\/v1\/places\/[\da-f]{8}-(?:[\da-f]{4}-){3}[\da-f]{12}$/i.test(path));
  const createMyPlace = request.method === "POST" && path === "/api/v1/places";
  const toBackend = createMyPlace || (mapRead && process.env.MEMBER_MAP_BACKEND === "1");
  if (!backend || !toBackend) {
    return NextResponse.next();
  }
  const target = new URL(path, backend);
  target.search = request.nextUrl.search;
  return NextResponse.rewrite(target);
}

export const config = { matcher: ["/api/v1/places", "/api/v1/places/:placeId"] };
