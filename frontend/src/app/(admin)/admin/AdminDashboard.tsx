"use client";

import { BadgeCheck, ChevronRight, EyeOff, Flag, Landmark, LogOut, Map, MapPinPlus, ReceiptText, UserX } from "lucide-react";
import Link from "next/link";
import type { ReactNode } from "react";
import { usePlaceSubmissions } from "@/entities/place-submission";
import { routes } from "@/shared/config/routes";
import { cn } from "@/shared/lib/cn";
import { Skeleton } from "@/shared/ui/display";
import { PageHeader } from "@/shared/ui/layout";
import { useAdminSummary, usePendingCreatorApplicationCount } from "./_api/adminApi";
import { useAdminLogout } from "./_lib/adminSession";

/** 관리자 홈: 처리할 일 개수와 각 관리 화면으로 가는 메뉴 */
export function AdminDashboard({ unifiedSummary = true }: { unifiedSummary?: boolean }) {
  const { data } = useAdminSummary(unifiedSummary);
  const creatorCount = usePendingCreatorApplicationCount();
  const { data: submissions } = usePlaceSubmissions();
  const pendingSubmissions = submissions?.filter((item) => item.status === "PENDING").length;
  const signOut = useAdminLogout();
  const pendingCreatorApplications = creatorCount.isSuccess ? creatorCount.data.pendingCreatorApplications : undefined;
  const summaryNote = unifiedSummary ? undefined : "미연동";

  const todo = unifiedSummary && data && pendingCreatorApplications !== undefined
    ? data.pendingReports + pendingCreatorApplications + data.pendingRefunds + data.scheduledSettlements
    : null;

  return (
    <div className="pb-10">
      <PageHeader
        label="Admin"
        title="찜콩 관리자"
        right={
          <button
            type="button"
            onClick={() => signOut.mutate()}
            disabled={signOut.isPending}
            className="inline-flex h-9 items-center gap-1 rounded-control border border-line px-3 text-[13px] font-medium"
          >
            <LogOut size={14} /> 로그아웃
          </button>
        }
      />
      <div className="px-5 pt-4">
        <div className="rounded-card bg-soft px-5 py-4">
          <p className="text-[13px] text-ink-sub">지금 처리할 일</p>
          {unifiedSummary && todo !== null ? (
            <p className="mt-0.5 text-[28px] font-bold tabular-nums">{todo}건</p>
          ) : unifiedSummary && creatorCount.isError ? (
            <p className="mt-1 text-[13px] leading-relaxed text-ink-sub">크리에이터 대기 건수를 확인하지 못했어요.</p>
          ) : unifiedSummary ? (
            <Skeleton className="mt-1 h-8 w-20" />
          ) : (
            <p className="mt-1 text-[13px] leading-relaxed text-ink-sub">크리에이터 심사 건수만 실제 대기 수예요. 환불·정산은 아직 연결되지 않아 합계를 만들지 않아요.</p>
          )}
        </div>

        <h2 className="mt-7 mb-2 text-[13px] font-bold text-ink-faint">운영</h2>
        <ul className="space-y-2">
          <Menu href={routes.adminReports()} icon={<Flag size={18} />} label="신고 처리" desc="게시물 · 댓글 · 사용자 · 컬렉션 신고" count={data?.pendingReports} countNote={summaryNote} />
          <Menu href={routes.adminUsers()} icon={<UserX size={18} />} label="사용자 제재" desc="경고 · 기간 정지 · 영구 정지" count={data?.sanctionedUsers} countLabel="제재 중" countNote={summaryNote} />
          <Menu href={routes.adminContents()} icon={<EyeOff size={18} />} label="콘텐츠 관리" desc="게시물 · 컬렉션 숨김" count={data?.hiddenContents} countLabel="숨김" countNote={summaryNote} />
          <Menu href={routes.adminPlaceSubmissions()} icon={<MapPinPlus size={18} />} label="제보 관리" desc="사용자가 직접 등록한 장소 심사" count={pendingSubmissions} />
          <Menu href={routes.adminPlaces()} icon={<Map size={18} />} label="지도 관리" desc="공용 장소 조회 및 관리" />
        </ul>

        <h2 className="mt-7 mb-2 text-[13px] font-bold text-ink-faint">크리에이터 · 결제</h2>
        <ul className="space-y-2">
          <Menu
            href={routes.adminCreators()}
            icon={<BadgeCheck size={18} />}
            label="크리에이터 심사"
            desc="신청 승인 · 반려"
            count={creatorCount.isSuccess ? pendingCreatorApplications : undefined}
            countNote={creatorCount.isError ? "확인 불가" : undefined}
          />
          <Menu href={routes.adminRefunds()} icon={<ReceiptText size={18} />} label="환불 처리" desc="유료 컬렉션 환불 신청" count={data?.pendingRefunds} countNote={summaryNote} />
          <Menu href={routes.adminSettlements()} icon={<Landmark size={18} />} label="정산 처리" desc="월별 크리에이터 정산 지급" count={data?.scheduledSettlements} countLabel="지급 예정" countNote={summaryNote} />
        </ul>
      </div>
    </div>
  );
}

function Menu({ href, icon, label, desc, count, countLabel = "대기", countNote }: { href: string; icon: ReactNode; label: string; desc: string; count?: number; countLabel?: string; countNote?: string }) {
  return (
    <li>
      <Link href={href} className="flex items-center gap-3 rounded-card border border-line px-4 py-3.5 active:bg-fill">
        <span className="flex size-10 shrink-0 items-center justify-center rounded-full bg-soft text-primary-deep">{icon}</span>
        <span className="min-w-0 flex-1">
          <span className="block text-[15px] font-bold">{label}</span>
          <span className="block truncate text-[12px] text-ink-sub">{desc}</span>
        </span>
        {countNote ? (
          <span className="text-[12px] font-bold text-ink-sub">{countNote}</span>
        ) : count !== undefined && count > 0 && (
          <span className={cn("rounded-full px-2 py-0.5 text-[12px] font-bold tabular-nums", countLabel === "대기" ? "bg-danger-soft text-danger" : "bg-fill text-ink-sub")}>
            {countLabel} {count}
          </span>
        )}
        <ChevronRight size={18} className="text-ink-faint" />
      </Link>
    </li>
  );
}
