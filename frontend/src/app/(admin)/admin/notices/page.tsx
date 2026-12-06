import type { Metadata } from "next";
import { NoticesScreen } from "./NoticesScreen";

export const metadata: Metadata = { title: "약관 · 공지 · 관리자" };

export const instant = false;

export default function Page() {
  return <NoticesScreen />;
}
