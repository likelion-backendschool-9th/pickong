import type { Metadata } from "next";
import { Suspense } from "react";
import { Skeleton } from "@/shared/ui/display";
import { VersionListScreen } from "./VersionListScreen";

export const metadata: Metadata = { title: "판매 버전" };

export default function CollectionVersionsPage({ params }: PageProps<"/collections/[collectionId]/versions">) {
  return (
    <Suspense fallback={<Skeleton className="h-dvh rounded-none" />}>
      {params.then(({ collectionId }) => (
        <VersionListScreen collectionId={collectionId} />
      ))}
    </Suspense>
  );
}
