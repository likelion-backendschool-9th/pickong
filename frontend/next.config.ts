import type { NextConfig } from "next";

/**
 * 브라우저의 /api/* 요청을 어디로 보낼지 정합니다. 둘 다 서버 시작(배포는 빌드) 시 읽는 환경 변수입니다.
 * - API_BASE_URL: 기본 목적지. 개발은 mock 서버(localhost:4000), 배포는 백엔드 주소
 * - BACKEND_URL: 개발 중에만 씁니다. 정하면 BACKEND_PATHS의 경로만 이 백엔드(예: localhost:8080)로 보내고,
 *   나머지(아직 백엔드에 없는 API)는 API_BASE_URL(mock)로 보냅니다. 정하지 않으면 전부 API_BASE_URL로 갑니다.
 */
const apiBaseUrl = (process.env.API_BASE_URL ?? "http://localhost:4000").replace(/\/+$/, "");
const backendUrl = process.env.BACKEND_URL?.replace(/\/+$/, "");
const adminPlaceDetailPath = "/api/v1/admin/places/:placeId";
/**
 * 업로드한 사진의 공개 도메인 (R2 버킷의 공개 주소 호스트). 개발: pub-xxxx.r2.dev, 운영: 버킷에 연결한 도메인
 * *.r2.dev처럼 넓게 열면 우리 이미지 최적화 서버가 남의 r2.dev 버킷 사진까지 변환해 주므로 정확한 호스트 하나만 허용함
 */
const mediaPublicHost = process.env.MEDIA_PUBLIC_HOST;

/**
 * 백엔드에 구현된 API. 백엔드에 새 API가 생기면 여기에 경로를 추가합니다.
 * 쿠키를 주고받는 소셜 로그인 시작 · 콜백도 /api/v1/auth 아래라 같이 백엔드로 갑니다.
 */
const BACKEND_PATHS = [
  "/api/v1/auth/:path*",
  "/api/v1/me",
  "/api/v1/me/social-accounts/:path*",
  "/api/v1/terms/:path*",
  "/api/v1/me/agreements",
  "/api/v1/me/agreements/:path*",
  "/api/v1/me/withdrawal",
  // 푸시 알림 설정. 화면의 '이벤트 · 혜택'은 위의 약관 동의(/me/agreements)로 바꿉니다
  "/api/v1/me/notification-settings",
  "/api/v1/admin/users/:path*",
  "/api/v1/admin/feeds/:path*",
  "/api/v1/admin/reports/:path*",
  "/api/v1/admin/auth/csrf",
  "/api/v1/admin/auth/login",
  "/api/v1/admin/auth/me",
  "/api/v1/admin/auth/logout",
  // count를 :applicationId보다 먼저 둡니다. /apply/count가 심사 경로로 잡히지 않게 합니다.
  "/api/v1/admin/creators/apply/count",
  "/api/v1/admin/creators/apply",
  "/api/v1/admin/creators/apply/:applicationId",
  "/api/v1/creators/apply",
  "/api/v1/me/creator",
  "/api/v1/admin/places",
  "/api/v1/admin/media/presigned",
  "/api/v1/admin/media/:mediaId/confirm",
  // 프로필 상단(사용자 정보)과 컬렉션 탭. 게시물 탭은 아래 피드 경로, 방문 탭(/users/:username/places)은 아직 mock입니다.
  "/api/v1/users/:username",
  "/api/v1/users/:username/collections",
  // 팔로우 · 취소 (#234). 팔로워 · 팔로잉 목록은 백엔드에 아직 없어 mock
  "/api/v1/users/:username/follow",
  // 차단 · 해제, 내 차단 목록 (#179). 채팅방의 차단 해제도 같은 경로 (#256)
  "/api/v1/users/:username/block",
  "/api/v1/me/blocks",
  // 피드: 목록 · 작성 · 상세(/feeds/places 지도도 이 패턴) · 좋아요 · 북마크 · 프로필 게시물 탭, 사진 업로드
  "/api/v1/feeds",
  "/api/v1/feeds/:id",
  "/api/v1/feeds/:id/likes",
  "/api/v1/feeds/:id/bookmarks",
  // 댓글: 목록 · 작성, 수정 · 삭제, 답글 목록, 댓글 좋아요
  "/api/v1/feeds/:id/comments",
  "/api/v1/feeds/:id/comments/:path*",
  "/api/v1/users/:username/feeds",
  "/api/v1/media/:path*",
  // 1:1 DM (목록 · 열기 · 내역 · 읽음). 보내기 · 실시간은 rewrites를 거치지 않는 WebSocket(NEXT_PUBLIC_WS_URL)입니다.
  "/api/v1/conversations",
  "/api/v1/conversations/:path*",
  // 장소 제보 화면은 관리자 로그인이 없어 mock에 둡니다. 백엔드로 보내면 목록이 비거나 로그인으로 이동합니다.
];

const nextConfig: NextConfig = {
  logging: {
    incomingRequests: {
      ignore: [/^\/api\/v1\/admin\/media\/[^/?]+\/upload(?:\?|$)/],
    },
  },
  output: "standalone",
  cacheComponents: true,
  devIndicators: false,
  partialPrefetching: true,
  images: {
    // 온보딩에서 기본값으로 보여 주는 소셜 계정 프로필 사진 (카카오 · Google)
    remotePatterns: [
      { protocol: "https", hostname: "*.kakaocdn.net" },
      { protocol: "https", hostname: "lh3.googleusercontent.com" },
      // 업로드한 사진 (Cloudflare R2 공개 주소). MEDIA_PUBLIC_HOST 하나만 허용
      ...(mediaPublicHost ? [{ protocol: "https" as const, hostname: mediaPublicHost }] : []),
      // 게시물 사진 서명 주소(계정ID.r2.cloudflarestorage.com, #231)는 넣지 않음: Photo가 최적화 없이 그려서(shared/lib/imageSource)
      // 호스트 검사를 거치지 않음. 넣으면 최적화 서버(/_next/image)가 아무 R2 계정의 주소든 받아서 변환해 줌
    ],
  },
  turbopack: {
    rules: {
      "*.css": {
        loaders: ["@tailwindcss/turbopack"],
        as: "*.css",
      },
    },
  },
  async rewrites() {
    // 위에서부터 처음 맞는 규칙이 적용됩니다.
    const toBackend = backendUrl ? [
      ...BACKEND_PATHS.map((source) => ({ source, destination: `${backendUrl}${source}` })),
      // The reserved Mock photo path must stay on the Mock server. Only capture on the source.
      { source: `${adminPlaceDetailPath}((?!mock-media(?:/|$))[^/]+)`, destination: `${backendUrl}${adminPlaceDetailPath}` },
    ] : [];
    return [...toBackend, { source: "/api/:path*", destination: `${apiBaseUrl}/api/:path*` }];
  },
};

export default nextConfig;
