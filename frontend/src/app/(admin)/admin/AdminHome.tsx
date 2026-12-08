"use client";

import { ChevronRight } from "lucide-react";
import Link from "next/link";
import { usePlaceSubmissions } from "@/entities/place-submission";
import { routes } from "@/shared/config/routes";
import { AdminDashboard } from "./AdminDashboard";
import { useAdminSession } from "./_lib/adminSession";
import { can } from "./_lib/permissions";
import { usePendingReportCount } from "./_lib/useAdminBadges";

/** 관리자 홈. 통계를 볼 수 없는 스태프는 처리할 일만 봄 (#502) */
export function AdminHome({ unifiedSummary }: { unifiedSummary?: boolean }) {
  const role = useAdminSession()?.role;
  return can(role, "VIEW_ANALYTICS") ? <AdminDashboard unifiedSummary={unifiedSummary} /> : <StaffHome />;
}

function StaffHome() {
  const pendingReports = usePendingReportCount();
  const { data: submissions } = usePlaceSubmissions();
  const pendingSubmissions = submissions?.filter((item) => item.status === "PENDING").length;
  const items = [
    { href: routes.adminReports(), label: "신고", count: pendingReports, unit: "처리 대기" },
    { href: routes.adminPlaceSubmissions(), label: "장소 제보", count: pendingSubmissions, unit: "처리 대기" },
    { href: routes.adminUsers(), label: "회원 관리", note: "경고 · 기간 정지" },
    { href: routes.adminContents(), label: "게시물", note: "숨김 · 복구" },
    { href: routes.adminComments(), label: "댓글 관리", note: "숨김 · 복구" },
  ];
  return (
    <div className="min-h-dvh bg-admin-backdrop">
      <div className="mx-auto max-w-[960px] px-8 py-8">
        <h1 className="text-[24px] leading-8 font-bold tracking-[-0.5px]">처리할 일</h1>
        <p className="mt-1 text-[13px] text-ink-sub">스태프는 회원 · 콘텐츠 · 신고 · 장소 제보를 맡아요. 영구 정지와 제재 해제는 관리자에게 요청해 주세요.</p>
        <ul className="mt-5 overflow-hidden rounded-xl border border-line bg-bg shadow-sm">
          {items.map((item) => (
            <li key={item.href} className="border-t border-line first:border-t-0">
              <Link href={item.href} className="flex items-center gap-3 px-5 py-4 hover:bg-admin-hover">
                <span className="flex-1 text-[14px] font-bold">{item.label}</span>
                {"unit" in item ? (
                  <span className="text-[13px] text-ink-sub tabular-nums">
                    {item.unit} <b className="text-ink">{item.count?.toLocaleString() ?? "-"}</b>건
                  </span>
                ) : (
                  <span className="text-[13px] text-ink-faint">{item.note}</span>
                )}
                <ChevronRight size={16} className="text-ink-faint" />
              </Link>
            </li>
          ))}
        </ul>
      </div>
    </div>
  );
}
