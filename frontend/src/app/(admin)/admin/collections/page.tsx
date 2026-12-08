import type { Metadata } from "next";
import { Suspense } from "react";
import { CollectionsScreen } from "./CollectionsScreen";
import Loading from "./loading";

export const metadata: Metadata = { title: "컬렉션 관리 | 관리자" };

export const instant = false;

export default function Page() {
  return (
    <Suspense fallback={<Loading />}>
      <CollectionsScreen />
    </Suspense>
  );
}
