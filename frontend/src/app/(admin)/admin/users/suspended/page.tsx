import type { Metadata } from "next";
import { Suspense } from "react";
import { SuspendedUsersScreen } from "./SuspendedUsersScreen";

export const metadata: Metadata = { title: "정지 회원 · 관리자" };

export const instant = false;

export default function Page() {
  return <Suspense fallback={<p className="p-5">정지 회원을 불러오는 중이에요.</p>}><SuspendedUsersScreen /></Suspense>;
}
