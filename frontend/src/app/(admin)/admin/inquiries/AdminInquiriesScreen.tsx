"use client";

import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { http } from "@/shared/api/http";
import { formatDotDate } from "@/shared/lib/date";
import { Button } from "@/shared/ui/Button";
import { Badge, ErrorState, Notice, Skeleton } from "@/shared/ui/display";
import { ReportCard, ReportPage } from "../_components/Report";

type Inquiry = { id: string; username: string; type: string; content: string; status: "PENDING" | "RESOLVED" | "CANCELLED"; createdAt: string };
const labels: Record<string, string> = { ACCOUNT: "계정", PLACE: "장소", CONTENT: "콘텐츠", PAYMENT: "결제", OTHER: "기타" };

export function AdminInquiriesScreen() {
  const client = useQueryClient();
  const [status, setStatus] = useState("PENDING");
  const { data = [], isPending, isError, error, refetch } = useQuery({ queryKey: ["admin-inquiries", status],
    queryFn: () => http.get<Inquiry[]>("/admin/inquiries", { query: { status } }) });
  const resolve = useMutation({ mutationFn: (id: string) => http.post<void>(`/admin/inquiries/${id}/resolve`, {}),
    onSuccess: () => client.invalidateQueries({ queryKey: ["admin-inquiries"] }) });
  return <ReportPage title="문의 처리" description="회원이 보낸 문의를 확인하고 처리 상태를 변경합니다."
    aside={<label className="text-[13px] text-ink-sub" htmlFor="inquiry-status">상태 <select id="inquiry-status" value={status}
      onChange={(event) => setStatus(event.target.value)} className="ml-2 rounded-control border border-line bg-bg px-3 py-2 text-ink">
      <option value="PENDING">접수됨</option><option value="RESOLVED">처리 완료</option><option value="CANCELLED">취소됨</option><option value="ALL">전체</option>
    </select></label>}>
    <ReportCard title="문의 목록" note="최근 100건">
      {resolve.isError && <Notice tone="danger" className="m-5">처리 상태를 바꾸지 못했어요. 다시 시도해 주세요.</Notice>}
      {isPending ? <Skeleton className="m-5 h-40" /> : isError ?
        <ErrorState message={error instanceof Error ? error.message : "문의를 불러오지 못했어요."} onRetry={() => refetch()} /> :
        data.length === 0 ? <p className="px-5 py-8 text-center text-[13px] text-ink-faint">해당 문의가 없어요.</p> :
          <ul className="divide-y divide-line">{data.map((item) => <li key={item.id} className="px-5 py-4">
            <div className="flex flex-wrap items-center gap-2 text-[13px] font-bold"><span>{labels[item.type] ?? item.type}</span>
              <span className="text-ink-sub">@{item.username}</span>
              <Badge tone={item.status === "PENDING" ? "lime" : "neutral"}>
                {item.status === "PENDING" ? "접수됨" : item.status === "CANCELLED" ? "취소됨" : "처리 완료"}</Badge>
            </div>
            <p className="mt-3 whitespace-pre-wrap break-words text-[14px] leading-relaxed">{item.content}</p>
            <div className="mt-3 flex items-center justify-between gap-3">
              <time className="text-[12px] text-ink-faint">{formatDotDate(item.createdAt)}</time>
              {item.status === "PENDING" && <Button size="sm" variant="outline" disabled={resolve.isPending}
                onClick={() => resolve.mutate(item.id)}>처리 완료</Button>}
            </div>
          </li>)}</ul>}
    </ReportCard>
  </ReportPage>;
}
