import type { Metadata } from "next";
import { StatusScreen } from "./StatusScreen";

export const metadata: Metadata = { title: "운영 상태 · 관리자" };

export const instant = false;

export default function Page() {
  return <StatusScreen />;
}
