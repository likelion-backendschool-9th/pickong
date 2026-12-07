import type { Metadata } from "next";
import { Suspense } from "react";
import { Skeleton } from "@/shared/ui/display";
import { AccountsScreen } from "./AccountsScreen";

export const metadata: Metadata = { title: "관리자 계정 · 관리자" };

export const instant = false;

export default function Page() {
  return (
    <Suspense fallback={<Skeleton className="m-5 h-48" />}>
      <AccountsScreen />
    </Suspense>
  );
}
