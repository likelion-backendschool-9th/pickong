import type { Metadata } from "next";
import { Suspense } from "react";
import { Skeleton } from "@/shared/ui/display";
import { MemberDetailScreen } from "./MemberDetailScreen";

export const metadata: Metadata = { title: "회원 상세 · 관리자" };

export const instant = false;

export default function Page({ params }: PageProps<"/admin/users/[userId]">) {
  return (
    <Suspense fallback={<Skeleton className="h-dvh rounded-none" />}>
      {params.then(({ userId }) => (
        <MemberDetailScreen userId={decodeURIComponent(userId)} />
      ))}
    </Suspense>
  );
}
