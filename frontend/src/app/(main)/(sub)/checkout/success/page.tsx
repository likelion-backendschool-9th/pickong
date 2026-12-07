import type { Metadata } from "next";
import { Suspense } from "react";
import { Skeleton } from "@/shared/ui/display";
import { CheckoutSuccessScreen } from "./CheckoutSuccessScreen";

export const metadata: Metadata = { title: "결제 확인" };

export default function CheckoutSuccessPage() {
  return (
    <Suspense fallback={<Skeleton className="h-dvh rounded-none" />}>
      <CheckoutSuccessScreen />
    </Suspense>
  );
}
