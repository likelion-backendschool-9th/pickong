"use client";

import { Bell, CalendarDays } from "lucide-react";
import Link from "next/link";
import { useEffect, useRef } from "react";
import {
  useMarkAllNotificationsRead,
  useMarkNotificationRead,
  useNotificationRealtime,
  useNotifications,
  useUnreadNotificationCount,
  type AppNotification,
} from "@/entities/notification";
import { errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { cn } from "@/shared/lib/cn";
import { formatRelative } from "@/shared/lib/date";
import { Avatar, EmptyState, ErrorState, Skeleton, Thumb } from "@/shared/ui/display";
import { TopBar } from "@/shared/ui/layout";
import { useToast } from "@/shared/ui/Toast";
import { describeNotification } from "./_lib/notificationText";

/** 앱 안 알림 목록 (common_blueprint 5.16). 누르면 읽음으로 바꾸고 이동합니다. */
export function NotificationsScreen() {
  useNotificationRealtime();
  const { data, isPending, isError, error, refetch, fetchNextPage, hasNextPage, isFetchingNextPage } = useNotifications();
  const unread = useUnreadNotificationCount();
  const markAll = useMarkAllNotificationsRead();
  const toast = useToast();
  const list = data?.pages.flatMap((p) => p.items) ?? [];

  // 맨 아래가 보이면 다음 페이지
  const bottomRef = useRef<HTMLDivElement>(null);
  useEffect(() => {
    const el = bottomRef.current;
    if (!el) return;
    const observer = new IntersectionObserver(
      (entries) => {
        if (entries[0].isIntersecting && hasNextPage && !isFetchingNextPage) void fetchNextPage();
      },
      { threshold: 0.1 },
    );
    observer.observe(el);
    return () => observer.disconnect();
  }, [fetchNextPage, hasNextPage, isFetchingNextPage]);

  const readAll = () =>
    markAll.mutate(undefined, { onError: (e) => toast({ message: errorMessage(e) }) });

  return (
    <div>
      <TopBar
        title="알림"
        backHref={routes.feed()}
        right={
          <button
            type="button"
            onClick={readAll}
            disabled={unread === 0 || markAll.isPending}
            className="mr-2 h-9 rounded-full px-3 text-[13px] font-medium text-primary-deep active:bg-fill disabled:text-ink-faint"
          >
            모두 읽음
          </button>
        }
      />
      {isPending ? (
        <div className="space-y-4 px-5 py-3">
          {[0, 1, 2].map((i) => (
            <div key={i} className="flex items-center gap-3">
              <Skeleton className="size-10 rounded-full" />
              <Skeleton className="h-4 flex-1" />
            </div>
          ))}
        </div>
      ) : isError ? (
        <ErrorState message={errorMessage(error)} onRetry={() => void refetch()} />
      ) : list.length === 0 ? (
        <EmptyState icon={<Bell size={24} />} title="새 알림이 없어요" description="팔로우 · 좋아요 · 댓글을 받거나 일정이 다가오면 여기에 알려 드려요." />
      ) : (
        <>
          <ul className="px-5">
            {list.map((n) => (
              <li key={n.id}>
                <NotificationRow n={n} />
              </li>
            ))}
          </ul>
          {isFetchingNextPage && <Skeleton className="mx-5 my-3 h-10" />}
          <div ref={bottomRef} className="h-1" />
        </>
      )}
    </div>
  );
}

function NotificationRow({ n }: { n: AppNotification }) {
  const markRead = useMarkNotificationRead();
  const { action, detail, href } = describeNotification(n);
  return (
    <Link
      href={href}
      onClick={() => {
        if (!n.read) markRead.mutate(n.id);
      }}
      className={cn("-mx-5 flex items-start gap-3 px-5 py-3.5 active:bg-fill", !n.read && "bg-soft")}
    >
      {n.actor ? (
        <Avatar src={n.actor.profileImageUrl} name={n.actor.username} size={40} />
      ) : (
        // 한 사람이 없는 알림(일정 알림)
        <span className="flex size-10 shrink-0 items-center justify-center rounded-full bg-accent-soft text-primary-deep">
          <CalendarDays size={20} aria-hidden />
        </span>
      )}
      <div className="min-w-0 flex-1">
        <p className="text-[14px] leading-snug">
          {n.actor && <span className="font-bold">{n.actor.username}</span>}
          {action}
        </p>
        {detail && <p className="mt-0.5 truncate text-[12px] text-ink-sub">{detail}</p>}
        <p className="mt-1 text-[11px] text-ink-faint">{formatRelative(n.createdAt)}</p>
      </div>
      {n.postImageUrl && <Thumb src={n.postImageUrl} alt="" className="size-11" />}
      {!n.read && <span className="sr-only">안 읽음</span>}
    </Link>
  );
}
