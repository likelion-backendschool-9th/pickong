import type { MetadataRoute } from "next";

/**
 * 웹 앱 매니페스트 (#383). iPhone · iPad는 홈 화면에 추가한 앱(standalone)에서만 웹 푸시를 받을 수 있어 필요합니다.
 * 아이콘은 public/icons에 있습니다. maskable은 Android가 원 · 둥근 사각형으로 잘라도 그림이 남도록 여백을 더 둔 판입니다.
 * iPhone 홈 화면 아이콘은 app/apple-icon.png(180px)입니다.
 */
export default function manifest(): MetadataRoute.Manifest {
  return {
    name: "찜콩 Pickong",
    short_name: "찜콩",
    start_url: "/feed",
    scope: "/",
    display: "standalone",
    background_color: "#ffffff",
    theme_color: "#ffffff",
    icons: [
      { src: "/icons/icon-192.png", sizes: "192x192", type: "image/png", purpose: "any" },
      { src: "/icons/icon-512.png", sizes: "512x512", type: "image/png", purpose: "any" },
      { src: "/icons/icon-maskable-512.png", sizes: "512x512", type: "image/png", purpose: "maskable" },
    ],
  };
}
