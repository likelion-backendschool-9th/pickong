"use client";

import { ChevronLeft, ExternalLink } from "lucide-react";
import Link from "next/link";
import { useState } from "react";
import { errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { cn } from "@/shared/lib/cn";
import { Button } from "@/shared/ui/Button";
import { Avatar, Badge, ErrorState, Skeleton, Thumb } from "@/shared/ui/display";
import { useMemberDetail, type MemberDetail } from "../../_api/memberApi";
import { REPORT_TARGET, reportReasonLabel, sanctionSummary } from "../../_lib/labels";
import { useSanctionSheets } from "../_components/useSanctionSheets";
import { canSanction } from "../_lib/sanctionPolicy";

const STATUS = {
  ACTIVE: { label: "정상", tone: "lime" }, SUSPENDED: { label: "정지", tone: "warning" }, BANNED: { label: "영구 정지", tone: "danger" },
  WITHDRAWN_PENDING: { label: "탈퇴 진행 중", tone: "neutral" }, WITHDRAWN: { label: "탈퇴 완료", tone: "neutral" },
} as const;

const TARGET: Record<string, string> = REPORT_TARGET;

const day = (at: string | null) => (at ? new Intl.DateTimeFormat("sv-SE", { timeZone: "Asia/Seoul" }).format(new Date(at)) : "-");

type Tab = "posts" | "comments" | "reports" | "sanctions";

function Rows({ empty, children }: { empty: string; children: React.ReactNode[] }) {
  return children.length ? <ul>{children}</ul> : <p className="px-5 py-12 text-center text-[13px] text-ink-faint">{empty}</p>;
}

const ROW = "flex items-center gap-3 border-t border-line px-5 py-3 first:border-t-0";

function Content({ tab, member }: { tab: Tab; member: MemberDetail }) {
  if (tab === "posts") {
    return (
      <Rows empty="게시물이 없어요">
        {member.posts.map((post) => (
          <li key={post.id} className={ROW}>
            <Thumb src={post.imageUrl} alt="" className="size-12" />
            <span className="min-w-0 flex-1">
              <span className="block truncate text-[13px] font-medium">{post.title || "(본문 없음)"}</span>
              <span className="block text-[12px] text-ink-faint">{day(post.createdAt)}</span>
            </span>
            {post.reportCount > 0 && <Badge tone="warning">신고 {post.reportCount}</Badge>}
            {post.hidden && <Badge tone="neutral">숨김</Badge>}
            <Link href={routes.post(post.id)} target="_blank" aria-label="게시물 열기" className="text-ink-faint hover:text-ink"><ExternalLink size={15} /></Link>
          </li>
        ))}
      </Rows>
    );
  }
  if (tab === "comments") {
    return (
      <Rows empty="댓글이 없어요">
        {member.comments.map((comment) => (
          <li key={comment.id} className={ROW}>
            <span className="min-w-0 flex-1">
              <span className="block break-words text-[13px]">{comment.content}</span>
              <span className="block text-[12px] text-ink-faint">{day(comment.createdAt)}</span>
            </span>
            {comment.hidden && <Badge tone="neutral">숨김</Badge>}
            <Link href={routes.post(comment.postId)} target="_blank" aria-label="원문 게시물 열기" className="text-ink-faint hover:text-ink"><ExternalLink size={15} /></Link>
          </li>
        ))}
      </Rows>
    );
  }
  if (tab === "reports") {
    return (
      <Rows empty="받은 신고가 없어요">
        {member.reports.map((report) => (
          <li key={report.id} className={ROW}>
            <span className="min-w-0 flex-1">
              <span className="block text-[13px] font-medium">{TARGET[report.targetType] ?? report.targetType}, {reportReasonLabel(report.reason as Parameters<typeof reportReasonLabel>[0])}</span>
              <span className="block break-words text-[12px] text-ink-sub">{report.detail ?? "상세 내용 없음"}</span>
            </span>
            <Badge tone={report.status === "PENDING" ? "warning" : "neutral"}>{report.status === "PENDING" ? "대기" : "처리됨"}</Badge>
            <span className="text-[12px] text-ink-faint tabular-nums">{day(report.createdAt)}</span>
          </li>
        ))}
      </Rows>
    );
  }
  return (
    <Rows empty="제재 이력이 없어요">
      {member.sanctionHistory.map((s) => (
        <li key={s.id} className={ROW}>
          <span className="min-w-0 flex-1">
            <span className="block text-[13px] font-medium">{sanctionSummary(s)}</span>
            <span className="block break-words text-[12px] text-ink-sub">{s.reason}</span>
          </span>
          <span className="text-right text-[12px] text-ink-faint tabular-nums">
            {day(s.startedAt)} 시작<br />{s.endedAt ? `${day(s.endedAt)} 해제` : s.until ? `${day(s.until)}까지` : "기한 없음"}
          </span>
        </li>
      ))}
    </Rows>
  );
}

export function MemberDetailScreen({ userId }: { userId: string }) {
  const { data, isError, error, refetch } = useMemberDetail(userId);
  const [tab, setTab] = useState<Tab>("posts");
  const { pending, canRevoke, openSanction, openRevoke, sheets } = useSanctionSheets();

  if (isError) return <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />;
  if (!data) return <Skeleton className="m-8 h-72" />;
  const { user } = data;
  const tabs: { key: Tab; label: string; count: number }[] = [
    { key: "posts", label: "게시물", count: user.postCount },
    { key: "comments", label: "댓글", count: data.commentCount },
    { key: "reports", label: "받은 신고", count: user.reportCount },
    { key: "sanctions", label: "제재 이력", count: data.sanctionHistory.length },
  ];
  const card = "rounded-xl border border-line bg-bg shadow-sm";

  return (
    <div className="space-y-4 px-8 py-8">
      <Link href={routes.adminUsers()} className="flex w-fit items-center gap-0.5 text-[13px] text-ink-sub hover:text-ink">
        <ChevronLeft size={14} aria-hidden /> 회원 목록
      </Link>

      <section className={cn(card, "flex flex-wrap items-center gap-4 p-5")}>
        <Avatar src={user.profileImageUrl} name={user.nickname} size={64} />
        <div className="min-w-0 flex-1">
          <h1 className="flex flex-wrap items-center gap-2 text-[20px] font-bold">
            {user.nickname}
            <Badge tone={STATUS[user.status].tone}>{STATUS[user.status].label}</Badge>
            {user.isCreator && <Badge tone="neutral">크리에이터</Badge>}
          </h1>
          <p className="text-[13px] text-ink-sub">@{user.username}, 가입 {day(data.joinedAt)}, 팔로워 {data.followerCount}, 팔로잉 {data.followingCount}</p>
        </div>
        <Link href={routes.user(user.username)} target="_blank" className="text-[13px] text-primary-deep hover:underline">서비스에서 보기</Link>
        <Button size="sm" variant="danger" disabled={pending || !canSanction(user.status, "WARNING")} onClick={() => openSanction(user)}>제재</Button>
      </section>

      {user.sanctions.length > 0 && (
        <section className={cn(card, "space-y-2 p-4")}>
          <h2 className="text-[13px] font-bold">지금 유효한 제재</h2>
          {user.sanctions.map((active) => (
            <div key={active.id} className="flex items-center gap-3 rounded-lg bg-warning-soft px-3 py-2">
              <p className="min-w-0 flex-1 break-words text-[13px] text-warning">{sanctionSummary(active)}, {active.reason}</p>
              {canRevoke && <Button size="sm" variant="outline" disabled={pending} onClick={() => openRevoke(user, active)}>해제</Button>}
            </div>
          ))}
        </section>
      )}

      <section className={cn(card, "overflow-hidden")}>
        <div role="tablist" className="flex gap-1 border-b border-line px-3">
          {tabs.map((t) => (
            <button key={t.key} type="button" role="tab" aria-selected={tab === t.key} onClick={() => setTab(t.key)}
              className={cn("-mb-px border-b-2 px-3 py-3 text-[13px]", tab === t.key ? "border-primary font-bold" : "border-transparent text-ink-sub")}>
              {t.label} <span className="tabular-nums">{t.count}</span>
            </button>
          ))}
        </div>
        <Content tab={tab} member={data} />
        <p className="border-t border-line px-5 py-2.5 text-[12px] text-ink-faint">각 목록은 최신 20건까지 보여 줘요.</p>
      </section>
      {sheets}
    </div>
  );
}
