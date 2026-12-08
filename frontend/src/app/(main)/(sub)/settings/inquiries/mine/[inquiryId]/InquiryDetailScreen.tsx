"use client";

import { useRouter, useSearchParams } from "next/navigation";
import { Suspense, useState } from "react";
import { errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { formatDotDate } from "@/shared/lib/date";
import { Button } from "@/shared/ui/Button";
import { Badge, ErrorState, Notice, Skeleton } from "@/shared/ui/display";
import { TopBar } from "@/shared/ui/layout";
import { inquiryLabels, inquiryStatusLabels, useCancelInquiry, useInquiry } from "../../_api/inquiriesApi";

export function InquiryDetailScreen({ inquiryId }: { inquiryId: string }) {
  return <Suspense fallback={<Skeleton className="m-5 h-48" />}><Detail inquiryId={inquiryId} /></Suspense>;
}

function Detail({ inquiryId }: { inquiryId: string }) {
  const router = useRouter();
  const rawPage = Number(useSearchParams().get("page") ?? "1");
  const page = Number.isInteger(rawPage) && rawPage >= 1 ? rawPage - 1 : 0;
  const { data, isPending, isError, error, refetch } = useInquiry(inquiryId);
  const cancel = useCancelInquiry(inquiryId);
  const [confirming, setConfirming] = useState(false);
  return <div>
    <TopBar title="문의 상세" backHref={routes.myInquiries(page)} />
    {isPending ? <Skeleton className="m-5 h-48" /> : isError ?
      <ErrorState message={errorMessage(error)} onRetry={() => refetch()} /> :
      <div className="space-y-5 px-5 pt-5 pb-8">
        <div className="flex items-center gap-2"><h1 className="text-[18px] font-bold">{inquiryLabels[data.type]}</h1>
          <Badge tone={data.status === "PENDING" ? "lime" : "neutral"}>{inquiryStatusLabels[data.status]}</Badge></div>
        <p className="text-[12px] text-ink-sub">접수 {formatDotDate(data.createdAt)}</p>
        <div className="min-h-32 whitespace-pre-wrap break-words rounded-card border border-line px-4 py-4 text-[14px] leading-relaxed">{data.content}</div>
        {data.status === "PENDING" && <div className="space-y-3">
          {confirming ? <div className="flex items-center gap-2"><span className="text-[13px]">이 문의를 취소할까요?</span>
            <Button size="sm" variant="danger" loading={cancel.isPending} onClick={() => cancel.mutate(undefined, { onSuccess: () => { setConfirming(false); router.refresh(); } })}>취소하기</Button>
            <Button size="sm" variant="outline" onClick={() => setConfirming(false)}>돌아가기</Button>
          </div> : <Button size="sm" variant="outline" onClick={() => setConfirming(true)}>문의 취소하기</Button>}
          {cancel.isError && <Notice tone="danger">{errorMessage(cancel.error)}</Notice>}
        </div>}
      </div>}
  </div>;
}
