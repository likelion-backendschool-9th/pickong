"use client";

import { Flag, ImagePlus, MessageCircle, UserPlus } from "lucide-react";
import Link from "next/link";
import { routes } from "@/shared/config/routes";
import { cn } from "@/shared/lib/cn";
import { useRecentActivity, type ActivityEvent } from "../_api/operationsApi";

const KINDS = {
  SIGNUP: { text: "가입했어요", icon: UserPlus, tone: "bg-admin-gauge/10 text-admin-gauge" },
  FEED: { text: "게시물을 올렸어요", icon: ImagePlus, tone: "bg-primary/10 text-primary" },
  COMMENT: { text: "댓글을 남겼어요", icon: MessageCircle, tone: "bg-fill text-ink-sub" },
  REPORT: { text: "신고를 접수했어요", icon: Flag, tone: "bg-danger-soft text-danger" },
} as const;

/** "방금", "5분 전", "3시간 전", "2일 전" */
export function timeAgo(at: string, now = Date.now()) {
  const minutes = Math.floor((now - new Date(at).getTime()) / 60_000);
  if (minutes < 1) return "방금";
  if (minutes < 60) return `${minutes}분 전`;
  if (minutes < 1440) return `${Math.floor(minutes / 60)}시간 전`;
  return `${Math.floor(minutes / 1440)}일 전`;
}

function target(event: ActivityEvent) {
  if (event.type === "REPORT") return routes.adminReports();
  return event.feedId ? routes.post(event.feedId) : routes.user(event.username);
}

export function RecentActivity() {
  const { data, isError } = useRecentActivity();
  if (!data || data.length === 0) {
    return <p className="border-t border-line px-5 py-10 text-center text-[13px] text-ink-faint">{isError ? "확인 불가" : data ? "아직 활동이 없어요" : "불러오는 중"}</p>;
  }
  return (
    <ol className="border-t border-line py-2">
      {data.map((event, i) => {
        const { text, icon: Icon, tone } = KINDS[event.type];
        return (
          <li key={`${event.type}-${event.at}-${i}`} className="relative">
            {i < data.length - 1 && <span className="absolute top-9 bottom-[-8px] left-[34px] w-px bg-line" aria-hidden />}
            <Link href={target(event)} target={event.type === "REPORT" ? undefined : "_blank"} className="flex items-center gap-3 px-5 py-2 hover:bg-fill">
              <span className={cn("relative flex size-7 shrink-0 items-center justify-center rounded-full", tone)}><Icon size={14} /></span>
              <span className="min-w-0 flex-1 truncate text-[13px]"><b>@{event.username}</b> <span className="text-ink-sub">{text}</span></span>
              <span className="shrink-0 text-[11px] text-ink-faint tabular-nums">{timeAgo(event.at)}</span>
            </Link>
          </li>
        );
      })}
    </ol>
  );
}
