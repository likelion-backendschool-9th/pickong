import type { Metadata } from "next";
import { Suspense } from "react";
import { Skeleton } from "@/shared/ui/display";
import { PurchaseSnapshotScreen } from "./PurchaseSnapshotScreen";

export const metadata: Metadata = { title: "구매 콘텐츠" };

export default function PurchaseSnapshotPage({ params }: PageProps<"/purchases/[purchaseId]/snapshot">) {
  return (
    <Suspense fallback={<Skeleton className="h-dvh rounded-none" />}>
      {params.then(({ purchaseId }) => (
        <PurchaseSnapshotScreen purchaseId={purchaseId} />
      ))}
    </Suspense>
  );
}
