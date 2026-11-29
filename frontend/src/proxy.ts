import { NextResponse, type NextRequest } from "next/server";

export function proxy(request: NextRequest) {
  const backend = process.env.BACKEND_URL;
  const path = request.nextUrl.pathname;
  const mapRead = path === "/api/v1/places" || /^\/api\/v1\/places\/[\da-f]{8}-(?:[\da-f]{4}-){3}[\da-f]{12}$/i.test(path);
  if (request.method !== "GET" || !mapRead
    || request.nextUrl.searchParams.get("_map") !== "member" || process.env.MEMBER_MAP_BACKEND !== "1" || !backend) {
    return NextResponse.next();
  }
  const target = new URL(path, backend);
  target.search = request.nextUrl.search;
  target.searchParams.delete("_map");
  return NextResponse.rewrite(target);
}

export const config = { matcher: ["/api/v1/places", "/api/v1/places/:placeId"] };
