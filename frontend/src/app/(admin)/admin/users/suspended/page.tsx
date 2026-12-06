import type { Metadata } from "next";
import { SuspendedUsersScreen } from "./SuspendedUsersScreen";

export const metadata: Metadata = { title: "정지 회원 · 관리자" };

export const instant = false;

export default function Page() {
  return <SuspendedUsersScreen />;
}
