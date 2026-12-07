import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { Suspense } from "react";
import { Skeleton } from "@/shared/ui/display";
import { AccountDetailScreen } from "./AccountDetailScreen";

export const metadata: Metadata = { title: "관리자 계정 상세 · 관리자" };

export const instant = false;

/** 관리자 id는 양의 정수 문자열 (common_blueprint 5.28) */
async function AccountDetail({ params }: { params: PageProps<"/admin/accounts/[adminId]">["params"] }) {
  const { adminId } = await params;
  if (!/^[1-9]\d{0,18}$/.test(adminId)) notFound();
  return <AccountDetailScreen adminId={adminId} />;
}

export default function Page({ params }: PageProps<"/admin/accounts/[adminId]">) {
  return (
    <Suspense fallback={<Skeleton className="m-8 h-64" />}>
      <AccountDetail params={params} />
    </Suspense>
  );
}
