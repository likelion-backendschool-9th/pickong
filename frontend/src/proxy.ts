import { NextResponse, type NextRequest } from "next/server";

// GET and POST share /places; Next rewrites alone cannot select by HTTP method.
export function proxy(request: NextRequest) {
  const backend = process.env.BACKEND_URL;
  const path = request.nextUrl.pathname;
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

export const config = { matcher: ["/api/v1/places", "/api/v1/places/:placeId", "/api/v1/saved-places"] };
