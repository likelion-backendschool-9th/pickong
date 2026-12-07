import type { Metadata } from "next";
import { Suspense } from "react";
import { Skeleton } from "@/shared/ui/display";
import { PurchaseDetailScreen } from "./PurchaseDetailScreen";

export const metadata: Metadata = { title: "구매 상세" };

export default function PurchaseDetailPage({ params }: PageProps<"/purchases/[purchaseId]">) {
  return (
    <Suspense fallback={<Skeleton className="h-dvh rounded-none" />}>
      {params.then(({ purchaseId }) => (
        <PurchaseDetailScreen purchaseId={purchaseId} />
      ))}
    </Suspense>
  );
}
