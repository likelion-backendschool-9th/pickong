import type { Metadata } from "next";
import { Suspense } from "react";
import { Skeleton } from "@/shared/ui/display";
import { CheckoutFailScreen } from "./CheckoutFailScreen";

export const metadata: Metadata = { title: "결제 실패" };

export default function CheckoutFailPage() {
  return (
    <Suspense fallback={<Skeleton className="h-dvh rounded-none" />}>
      <CheckoutFailScreen />
    </Suspense>
  );
}
