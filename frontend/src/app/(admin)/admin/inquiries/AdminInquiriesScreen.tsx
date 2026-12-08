"use client";

import { useState } from "react";
import { formatDotDate } from "@/shared/lib/date";
import { Button } from "@/shared/ui/Button";
import { Badge, ErrorState, Notice, Skeleton } from "@/shared/ui/display";
import { ReportCard, ReportPage } from "../_components/Report";
import { type AdminInquiry, type AdminInquiryFilter, type InquiryIssueKind, type InquiryRootCause, useAdminInquiries, useClassifyInquiry, useResolveInquiry } from "./_api/inquiriesApi";


const labels: Record<string, string> = { ACCOUNT: "계정", PLACE: "장소", CONTENT: "콘텐츠", PAYMENT: "결제", OTHER: "기타" };
const issueLabels: Record<InquiryIssueKind, string> = { BUG: "오류", USABILITY: "사용 방법", POLICY: "정책", FEATURE_REQUEST: "기능 요청", OTHER: "기타" };
const causeLabels: Record<InquiryRootCause, string> = { PRODUCT: "제품 동작", INFORMATION: "안내 부족", POLICY: "운영 정책", EXTERNAL: "외부 요인", UNKNOWN: "조사 중" };

export function AdminInquiriesScreen() {
  const [status, setStatus] = useState<AdminInquiryFilter>("PENDING");
  const { data = [], isPending, isError, error, refetch } = useAdminInquiries(status);
  const resolve = useResolveInquiry();
  return <ReportPage title="문의 처리" description="회원이 보낸 문의를 확인하고 처리 상태를 변경합니다."
    aside={<label className="text-[13px] text-ink-sub" htmlFor="inquiry-status">상태 <select id="inquiry-status" value={status}
      onChange={(event) => setStatus(event.target.value as AdminInquiryFilter)} className="ml-2 rounded-control border border-line bg-bg px-3 py-2 text-ink">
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
            <InquiryAnalysisEditor key={`${item.id}-${item.issueKind}-${item.rootCause}`} inquiry={item} />
            <div className="mt-3 flex items-center justify-between gap-3">
              <time className="text-[12px] text-ink-faint">{formatDotDate(item.createdAt)}</time>
              {item.status === "PENDING" && <Button size="sm" variant="outline" disabled={resolve.isPending}
                onClick={() => resolve.mutate(item.id)}>처리 완료</Button>}
            </div>
          </li>)}</ul>}
    </ReportCard>
  </ReportPage>;
}

function InquiryAnalysisEditor({ inquiry }: { inquiry: AdminInquiry }) {
  const [issueKind, setIssueKind] = useState<InquiryIssueKind | "">(inquiry.issueKind ?? "");
  const [rootCause, setRootCause] = useState<InquiryRootCause | "">(inquiry.rootCause ?? "");
  const classify = useClassifyInquiry();
  const ready = issueKind !== "" && rootCause !== "";
  const changed = issueKind !== (inquiry.issueKind ?? "") || rootCause !== (inquiry.rootCause ?? "");
  return <div className="mt-3 flex flex-wrap items-center gap-2 text-[12px]">
    <span className="text-ink-sub">문제 분류</span>
    <select aria-label="세부 문제" value={issueKind} onChange={(event) => setIssueKind(event.target.value as InquiryIssueKind | "")}
      className="rounded-control border border-line bg-bg px-2 py-1.5 text-ink">
      <option value="">세부 문제 선택</option>
      {Object.entries(issueLabels).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
    </select>
    <select aria-label="문제 원인" value={rootCause} onChange={(event) => setRootCause(event.target.value as InquiryRootCause | "")}
      className="rounded-control border border-line bg-bg px-2 py-1.5 text-ink">
      <option value="">원인 선택</option>
      {Object.entries(causeLabels).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
    </select>
    <Button size="sm" variant="outline" disabled={!ready || !changed || classify.isPending}
      onClick={() => { if (ready) classify.mutate({ id: inquiry.id, issueKind, rootCause }); }}>분류 저장</Button>
    {classify.isError && <span className="text-danger">분류를 저장하지 못했어요.</span>}
  </div>;
}
