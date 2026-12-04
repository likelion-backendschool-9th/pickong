import type { MetadataRoute } from "next";

/**
 * 웹 앱 매니페스트 (#383). iPhone · iPad는 홈 화면에 추가한 앱(standalone)에서만 웹 푸시를 받을 수 있어 필요합니다.
 * 앱 아이콘(192 · 512px PNG)은 디자인이 정해지면 public/icons에 넣고 여기에 추가합니다.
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
    icons: [{ src: "/favicon.ico", sizes: "48x48", type: "image/x-icon" }],
  };
}
