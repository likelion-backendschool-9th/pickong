import type { Metadata } from "next";
import { WithdrawalsScreen } from "./WithdrawalsScreen";

export const metadata: Metadata = { title: "탈퇴 분석 · 관리자" };

export const instant = false;

export default function Page() {
  return <WithdrawalsScreen />;
}
