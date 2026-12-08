import type { Metadata } from "next";
import { Suspense } from "react";
import { Skeleton } from "@/shared/ui/display";
import { AccessLogScreen } from "./AccessLogScreen";

export const metadata: Metadata = { title: "접속 기록 · 관리자" };

export const instant = false;

export default function Page() {
  return (
    <Suspense fallback={<Skeleton className="m-5 h-48" />}>
      <AccessLogScreen />
    </Suspense>
  );
}
