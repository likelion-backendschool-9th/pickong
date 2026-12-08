"use client";

import { ChevronRight } from "lucide-react";
import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { formatDotDate } from "@/shared/lib/date";
import { Button } from "@/shared/ui/Button";
import { Badge, EmptyState, ErrorState, Skeleton } from "@/shared/ui/display";
import { TopBar } from "@/shared/ui/layout";
import { inquiryLabels, inquiryStatusLabels, useMyInquiries } from "../_api/inquiriesApi";

export function MyInquiriesScreen() {
  const router = useRouter();
  const raw = Number(useSearchParams().get("page") ?? "1");
  const page = Number.isInteger(raw) && raw >= 1 && raw <= 10_001 ? raw - 1 : 0;
  const { data, isPending, isError, error, refetch } = useMyInquiries(page);

  return <div>
    <TopBar title="내 문의" backHref={routes.inquiries()} />
    {isPending ? <Skeleton className="m-5 h-48" /> : isError ?
      <ErrorState message={errorMessage(error)} onRetry={() => refetch()} /> :
      <div className="px-5 pt-2 pb-8">
        {data.items.length === 0 ? <EmptyState title="문의 내역이 없어요" description="궁금한 점이 있으면 문의를 남겨 주세요." /> :
          <ul className="divide-y divide-line">{data.items.map((item) =>
            <li key={item.id}><Link href={`${routes.inquiry(item.id)}?page=${page + 1}`} className="flex min-h-20 items-center gap-3 py-4">
              <span className="min-w-0 flex-1">
                <span className="flex items-center gap-2"><span className="text-[15px] font-bold">{inquiryLabels[item.type]}</span>
                  <Badge tone={item.status === "PENDING" ? "lime" : "neutral"}>{inquiryStatusLabels[item.status]}</Badge></span>
                <span className="mt-1 block truncate text-[13px] text-ink-sub">{item.content}</span>
                <span className="mt-1 block text-[12px] text-ink-faint">{formatDotDate(item.createdAt)}</span>
              </span><ChevronRight size={18} className="shrink-0 text-ink-faint" />
            </Link></li>)}</ul>}
        <nav aria-label="문의 페이지" className="mt-5 flex items-center justify-end gap-3 text-[13px]">
          <span className="text-ink-faint tabular-nums">{page + 1}쪽</span>
          <Button size="sm" variant="outline" disabled={page === 0} onClick={() => router.push(routes.myInquiries(page - 1))}>이전</Button>
          <Button size="sm" variant="outline" disabled={!data.hasNext} onClick={() => router.push(routes.myInquiries(page + 1))}>다음</Button>
        </nav>
      </div>}
  </div>;
}
