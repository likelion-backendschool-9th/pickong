"use client";

import { ExternalLink } from "lucide-react";
import Link from "next/link";
import { useRef, useState } from "react";
import { errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { formatDotDate } from "@/shared/lib/date";
import { Button } from "@/shared/ui/Button";
import { Tabs } from "@/shared/ui/controls";
import { Avatar, Badge, EmptyState, ErrorState, Notice, Skeleton } from "@/shared/ui/display";
import { SearchInput } from "@/shared/ui/form";
import { TopBar } from "@/shared/ui/layout";
import { useToast } from "@/shared/ui/Toast";
import { useCreatorApplications, useReviewCreator, type CreatorApplicationReview } from "../_api/adminApi";
import { ReasonSheet } from "../_components/ReasonSheet";
import { useAdminSession } from "../_lib/adminSession";
import { can } from "../_lib/permissions";
import { CreatorGradeAssignmentSheet, CreatorGradePanel } from "./CreatorGradeSheets";
import { oneOf } from "../_lib/urlParams";
import { useAdminSearch } from "../_lib/useAdminSearch";
import { claimSubmit } from "@/shared/lib/claimSubmit";
import { canShowCreatorReviewActions, canSubmitCreatorReview } from "./creatorReview";

const CATEGORY: Record<string, string> = { CAFE: "카페", FOOD: "맛집", TRAVEL: "여행 · 나들이", CULTURE: "전시 · 문화", ETC: "기타" };

export function CreatorReviewScreen() {
  const session = useAdminSession();
  const role = session?.role;
  const { params, setParam } = useAdminSearch();
  const tab = oneOf(params.get("status"), ["PENDING", "REVIEWED", "GRADES"] as const, "PENDING");
  const canReview = can(role, "REVIEW_CREATORS");
  const showingGrades = tab === "GRADES" && canReview;
  const status = tab === "REVIEWED" ? "REVIEWED" : "PENDING";
  const setStatus = (value: string) => setParam("status", value, "PENDING");
  const { data, isPending, isError, error, refetch } = useCreatorApplications(status, !showingGrades);
  const review = useReviewCreator();
  const toast = useToast();
  const [rejecting, setRejecting] = useState<CreatorApplicationReview | null>(null);
  const [assigning, setAssigning] = useState<NonNullable<CreatorApplicationReview["applicant"]> | null>(null);
  const query = params.get("q") ?? "";
  const setQuery = (value: string) => setParam("q", value);
  const category = params.get("category") ?? "";
  const setCategory = (value: string) => setParam("category", value);
  const keyword = query.trim().toLowerCase();
  const rows = (data ?? []).filter((a) => (!category || a.category === category)
    && (!keyword || `${a.applicant?.nickname ?? ""} ${a.applicant?.username ?? ""}`.toLowerCase().includes(keyword)));
  const submitting = useRef(false);
  const releaseSubmit = () => {
    submitting.current = false;
  };

  const reviewingId = review.isPending ? review.variables?.id : undefined;
  const showActions = (application: CreatorApplicationReview) => canShowCreatorReviewActions(role, application);

  return (
    <div>
      <TopBar title="크리에이터 심사" backHref={routes.admin()} className="lg:px-5 lg:[&>button]:hidden" />
      <div className="admin-panel">
      <div className="admin-tabs">
        <Tabs
          items={[
            { value: "PENDING", label: "심사 대기" },
            { value: "REVIEWED", label: "심사 완료" },
            ...(canReview ? [{ value: "GRADES", label: "등급 관리" }] : []),
          ]}
          value={showingGrades ? "GRADES" : status}
          onChange={setStatus}
        />
      </div>
      {showingGrades ? <CreatorGradePanel role={role} /> : <>
      <div className="admin-toolbar">
        <SearchInput value={query} onChange={(e) => setQuery(e.target.value)} placeholder="이름, 아이디 검색" aria-label="신청자 검색" />
        <select className="h-9 rounded-md border border-line bg-bg px-3 text-[13px]" aria-label="분야" value={category} onChange={(e) => setCategory(e.target.value)}>
          <option value="">모든 분야</option>
          {Object.entries(CATEGORY).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
        </select>
        {data && <p className="ml-auto text-[12px] text-ink-faint tabular-nums">{rows.length} / {data.length}건</p>}
      </div>
      {isPending ? (
        <Skeleton className="m-5 h-48" />
      ) : isError ? (
        <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />
      ) : data.length === 0 ? (
        <EmptyState title={status === "PENDING" ? "심사할 신청이 없어요" : "심사한 신청이 없어요"} />
      ) : rows.length === 0 ? (
        <EmptyState title="조건에 맞는 신청이 없어요" />
      ) : (
        <div className="admin-scroll">
          <table className="admin-table">
            <thead>
              <tr>
                <th>신청자</th>
                <th>분야 / 신청일</th>
                <th>신청 내용</th>
                <th className="text-right">상태 / 처리</th>
              </tr>
            </thead>
            <tbody>
              {rows.map((a) => (
                <tr key={a.id}>
                  <td className="whitespace-nowrap">
                    <div className="flex items-center gap-2.5">
                      <Avatar src={a.applicant?.profileImageUrl} name={a.applicant?.nickname ?? "?"} size={32} />
                      <span>
                        <span className="block font-bold">{a.applicant?.nickname}</span>
                        {a.applicant ? (
                          <Link href={`${routes.adminUsers()}?q=${encodeURIComponent(a.applicant.username)}`} className="block text-primary-deep hover:underline">@{a.applicant.username}</Link>
                        ) : null}
                      </span>
                    </div>
                  </td>
                  <td className="whitespace-nowrap">
                    {(a.category && CATEGORY[a.category]) ?? a.category ?? "분야 없음"}
                    <span className="block text-ink-faint tabular-nums">{formatDotDate(a.submittedAt)} 신청</span>
                    {a.reviewedAt && <span className="block text-ink-faint tabular-nums">{formatDotDate(a.reviewedAt)} 심사</span>}
                  </td>
                  <td className="max-w-md break-words">
                    <p><b className="mr-1.5 text-ink-faint">소개</b>{a.intro}</p>
                    <p className="mt-1"><b className="mr-1.5 text-ink-faint">계획</b>{a.plan}</p>
                    {a.channelUrl && (
                      <a href={a.channelUrl} target="_blank" rel="noreferrer noopener" className="mt-1 inline-flex items-center gap-1 text-primary-deep underline underline-offset-2">
                        {a.channelUrl} <ExternalLink size={12} />
                      </a>
                    )}
                    {a.status !== "PENDING" && a.rejectReason && <p className="mt-1 text-danger">반려 사유: {a.rejectReason}</p>}
                  </td>
                  <td>
                    <div className="flex justify-end gap-1.5">
                      {a.status !== "PENDING" && <Badge tone={a.status === "APPROVED" ? "lime" : "danger"}>{a.status === "APPROVED" ? "승인" : "반려"}</Badge>}
                      {canReview && a.status === "APPROVED" && a.applicant && <Button size="sm" variant="outline"
                        onClick={() => setAssigning(a.applicant)}>등급 배정</Button>}
                      {a.status === "PENDING" && showActions(a) ? (
                        <>
                          <Button size="sm" variant="outline" disabled={review.isPending} onClick={() => { if (canSubmitCreatorReview(role, a, review.isPending)) setRejecting(a); }}>
                            반려
                          </Button>
                          <Button
                            size="sm"
                            loading={reviewingId === a.id}
                            disabled={review.isPending}
                            onClick={() => {
                              if (!claimSubmit(submitting, canSubmitCreatorReview(role, a, review.isPending))) return;
                              review.mutate(
                                { id: a.id, approve: true },
                                {
                                  onSuccess: () => toast({ message: `${a.applicant?.nickname ?? "회원"}님을 크리에이터로 승인했어요` }),
                                  onSettled: releaseSubmit,
                                },
                              );
                            }}
                          >
                            승인
                          </Button>
                        </>
                      ) : a.status === "PENDING" ? (
                        <span className="text-ink-sub">{role && (role === "SUPER_ADMIN" || role === "OPERATOR") ? "이 신청은 지금 심사할 수 없어요." : "조회만 할 수 있어요."}</span>
                      ) : null}
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      {review.isError && !rejecting && <Notice tone="danger" className="mx-5 mt-3">{errorMessage(review.error)}</Notice>}

      </>}
      </div>
      {canReview && assigning && <CreatorGradeAssignmentSheet username={assigning.username} name={assigning.nickname}
        onClose={() => setAssigning(null)} />}
      <ReasonSheet
        open={!!rejecting}
        title="신청 반려"
        description={`${rejecting?.applicant?.nickname ?? ""}님에게 반려 사유가 안내되고, 내용을 보완해 다시 신청할 수 있어요.`}
        placeholder="반려 사유 (예: 직접 촬영한 사진 · 후기가 더 필요해요)"
        confirmLabel="반려"
        danger
        loading={review.isPending}
        error={review.isError ? review.error : null}
        onClose={() => {
          setRejecting(null);
          review.reset();
        }}
        onConfirm={(reason) => {
          if (!rejecting || !claimSubmit(submitting, canSubmitCreatorReview(role, rejecting, review.isPending))) return;
          review.mutate(
            { id: rejecting.id, approve: false, rejectReason: reason },
            {
              onSuccess: () => {
                toast({ message: "신청을 반려했어요" });
                setRejecting(null);
              },
              onSettled: releaseSubmit,
            },
          );
        }}
      />
    </div>
  );
}
