import type { Metadata } from "next";
import { RetentionScreen } from "./RetentionScreen";

export const metadata: Metadata = { title: "활성 · 재방문 · 관리자" };

export const instant = false;

export default function Page() {
  return <RetentionScreen />;
}
