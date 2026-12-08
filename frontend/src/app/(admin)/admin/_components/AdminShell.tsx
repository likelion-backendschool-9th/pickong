"use client";

import { Activity, Headphones, BadgeCheck, Ban, History, ChartColumn, Flag, Images, Landmark, LayoutDashboard, LibraryBig, LogIn, LogOut, Map, MapPinPlus, Megaphone, MessageSquare, ReceiptText, ScrollText, Server, ShieldCheck, UserLock, UserMinus, Users, Wallet } from "lucide-react";
import Link from "next/link";
import { usePathname } from "next/navigation";
import { Suspense, type ReactNode } from "react";
import { routes } from "@/shared/config/routes";
import { cn } from "@/shared/lib/cn";
import { EmptyState, Skeleton } from "@/shared/ui/display";
import { useAdminLogout, useAdminSession } from "../_lib/adminSession";
import { canOpen, ROLE_LABEL, type AdminRole } from "../_lib/permissions";
import { useAdminBadges } from "../_lib/useAdminBadges";

const GROUPS = [
  { title: null, items: [{ href: routes.admin(), label: "대시보드", icon: LayoutDashboard }] },
  {
    title: "회원",
    items: [
      { href: routes.adminUsers(), label: "회원 관리", icon: Users },
      { href: routes.adminSuspendedUsers(), label: "정지 회원", icon: UserLock },
      { href: routes.adminWithdrawals(), label: "탈퇴 분석", icon: UserMinus },
    ],
  },
  {
    title: "콘텐츠",
    items: [
      { href: routes.adminContents(), label: "게시물", icon: Images },
      { href: routes.adminCollections(), label: "컬렉션", icon: LibraryBig },
      { href: routes.adminComments(), label: "댓글 관리", icon: MessageSquare },
      { href: routes.adminReports(), label: "신고 처리", icon: Flag },
      { href: routes.adminInquiries(), label: "문의 처리", icon: MessageSquare },
    ],
  },
  {
    title: "장소",
    items: [
      { href: routes.adminPlaceSubmissions(), label: "제보 관리", icon: MapPinPlus },
      { href: routes.adminPlaces(), label: "지도 관리", icon: Map },
    ],
  },
  {
    title: "분석",
    items: [
      { href: routes.adminInflow(), label: "유입 분석", icon: LogIn },
      { href: routes.adminActivity(), label: "활성 · 재방문", icon: Activity },
      { href: routes.adminPerformance(), label: "콘텐츠 성과", icon: ChartColumn },
      { href: routes.adminVoc(), label: "VOC 분석", icon: Headphones },
    ],
  },
  {
    title: "크리에이터 · 매출",
    items: [
      { href: routes.adminCreators(), label: "크리에이터 심사", icon: BadgeCheck },
      { href: routes.adminSales(), label: "매출 현황", icon: Wallet },
      { href: routes.adminRefunds(), label: "환불 처리", icon: ReceiptText },
      { href: routes.adminSettlements(), label: "정산 처리", icon: Landmark },
    ],
  },
  {
    title: "시스템",
    items: [
      { href: routes.adminAuditLogs(), label: "감사 기록", icon: ScrollText },
      { href: routes.adminAccounts(), label: "관리자 계정", icon: ShieldCheck },
      { href: routes.adminAccessLogs(), label: "접속 기록", icon: History },
      { href: routes.adminIpBlocks(), label: "IP 차단", icon: Ban },
      { href: routes.adminNotices(), label: "약관 · 공지", icon: Megaphone },
      { href: routes.adminStatus(), label: "운영 상태", icon: Server },
    ],
  },
];

/** 관리자 공통 틀: 왼쪽 메뉴 + 본문. 좁은 화면에서는 메뉴가 위에서 가로로 스크롤 */
export function AdminShell({ children }: { children: ReactNode }) {
  const signOut = useAdminLogout();
  const session = useAdminSession();
  const role = session?.role;
  return (
    <div className="flex min-h-dvh flex-col lg:flex-row">
      <aside className="flex print:hidden shrink-0 items-center border-b border-line bg-admin-side lg:sticky lg:top-0 lg:h-dvh lg:w-60 lg:flex-col lg:items-stretch lg:border-r lg:border-b-0">
        <p className="hidden items-center gap-2 px-5 pt-5 pb-3 text-[14px] font-bold lg:flex">
          <span className="flex size-7 items-center justify-center rounded-md bg-ink text-[13px] text-white">찜</span>
          찜콩 관리자
        </p>
        {/* 상세 경로에서는 usePathname이 Suspense를 요구함 (cacheComponents) */}
        <Suspense fallback={<AdminNav pathname="" role={role} />}>
          <ActiveAdminNav role={role} />
        </Suspense>
        <div className="flex shrink-0 items-center gap-2 px-3 py-2 lg:border-t lg:border-line lg:px-5 lg:py-3">
          {session && (
            <span className="hidden min-w-0 flex-1 truncate text-[12px] text-ink-sub lg:block">
              <span className="font-bold text-ink">{session.username}</span> · {ROLE_LABEL[session.role] ?? session.role}
            </span>
          )}
          <button
            type="button"
            onClick={() => signOut.mutate()}
            disabled={signOut.isPending}
            className="inline-flex h-8 items-center gap-1.5 rounded-md px-2 text-[12px] text-ink-sub hover:bg-fill"
          >
            <LogOut size={14} /> 로그아웃
          </button>
        </div>
      </aside>
      <main className="min-w-0 flex-1 bg-bg">
        {/* 주소를 알기 전에는 권한을 판단할 수 없으므로 본문 대신 자리만 그림. 권한 없는 페이지가 먼저 API를 부르지 않게 (#502) */}
        <Suspense fallback={<ContentSkeleton />}>
          <AdminContent role={role}>{children}</AdminContent>
        </Suspense>
      </main>
    </div>
  );
}

const matches = (href: string, pathname: string) => pathname === href || pathname.startsWith(`${href}/`);

/** 여러 메뉴가 맞으면 가장 긴 주소만 선택 (/admin/users와 /admin/users/suspended) */
function isActive(href: string, pathname: string) {
  if (href === routes.admin()) return pathname === href;
  return matches(href, pathname) && !GROUPS.some((g) => g.items.some((item) => item.href.length > href.length && matches(item.href, pathname)));
}

/** 목록은 넓게, 상세와 입력 화면은 읽기 좋은 폭으로. 역할로 열 수 없는 메뉴는 주소로 들어와도 본문 대신 안내 (#502) */
function AdminContent({ role, children }: { role?: AdminRole; children: ReactNode }) {
  const pathname = usePathname() ?? "";
  if (role && !canOpen(role, pathname)) {
    return <EmptyState title="이 메뉴를 볼 권한이 없어요" description="필요하면 상위 관리자에게 요청해 주세요." />;
  }
  // 대시보드는 회색 바탕을 화면 끝까지 칠하므로 바깥 여백과 최대 폭을 두지 않음
  if (pathname === routes.admin()) return <div className="w-full">{children}</div>;
  const detail = /^\/admin\/(places|place-submissions)\/./.test(pathname);
  return <div className={cn("w-full py-2", detail ? "mx-auto my-4 max-w-3xl rounded-card border border-line bg-bg" : "max-w-[1440px]")}>{children}</div>;
}

function ContentSkeleton() {
  return (
    <div className="w-full max-w-[1440px] space-y-3 px-8 py-8" aria-busy="true">
      <Skeleton className="h-7 w-40" />
      <Skeleton className="h-64 w-full" />
    </div>
  );
}

function ActiveAdminNav({ role }: { role?: AdminRole }) {
  return <AdminNav pathname={usePathname() ?? ""} badges={useAdminBadges(role)} role={role} />;
}

/** role을 주면 그 역할이 열 수 있는 메뉴만, 빈 묶음은 빼고 보여 줌 */
export function visibleGroups(role?: AdminRole) {
  if (!role) return GROUPS;
  return GROUPS.map((group) => ({ ...group, items: group.items.filter((item) => canOpen(role, item.href)) }))
    .filter((group) => group.items.length > 0);
}

export function AdminNav({ pathname, badges = {}, role }: { pathname: string; badges?: Record<string, number | undefined>; role?: AdminRole }) {
  return (
    <nav aria-label="관리자 메뉴" className="scrollbar-none flex min-w-0 flex-1 gap-1 overflow-x-auto px-3 py-2 lg:block lg:overflow-y-auto">
      {visibleGroups(role).map((group) => (
        <div key={group.title ?? "home"} className="flex shrink-0 gap-1 lg:mb-4 lg:block lg:space-y-0.5">
          {group.title && <p className="hidden px-2.5 pb-1 text-[11px] font-medium text-ink-faint lg:block">{group.title}</p>}
          {group.items.map(({ href, label, icon: Icon }) => {
            const active = isActive(href, pathname);
            return (
              <Link
                key={href}
                href={href}
                aria-current={active ? "page" : undefined}
                className={cn(
                  "flex shrink-0 items-center gap-2.5 rounded-md px-2.5 py-1.5 text-[13px] whitespace-nowrap",
                  active ? "bg-admin-selected font-bold text-ink" : "text-ink-sub hover:bg-admin-hover hover:text-ink",
                )}
              >
                <Icon size={15} /> {label}
                <NavBadge count={badges[href]} />
              </Link>
            );
          })}
        </div>
      ))}
    </nav>
  );
}

function NavBadge({ count }: { count?: number }) {
  if (!count) return null;
  return (
    <span className="ml-auto rounded-full bg-danger px-1.5 text-[11px] leading-[18px] font-bold text-white tabular-nums">
      <span aria-hidden>+{count > 99 ? "99" : count}</span>
      <span className="sr-only">처리 대기 {count}건</span>
    </span>
  );
}
