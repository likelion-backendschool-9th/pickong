"use client";

import { Bell } from "lucide-react";
import Link from "next/link";
import { useNotificationRealtime, useUnreadNotificationCount } from "@/entities/notification";
import { routes } from "@/shared/config/routes";

/** 홈 상단 종 아이콘. 안 읽은 알림이 있으면 점을 보여 줍니다(새 알림은 실시간으로 반영, common 5.16). */
export function NotificationBell() {
  useNotificationRealtime();
  const unread = useUnreadNotificationCount();
  return (
    <Link
      href={routes.notifications()}
      aria-label={unread > 0 ? "알림, 새 알림 있음" : "알림"}
      className="relative inline-flex size-10 items-center justify-center rounded-full text-ink active:bg-fill"
    >
      <Bell size={21} strokeWidth={1.8} />
      {unread > 0 && <span className="absolute top-[9px] right-[10px] size-[6px] rounded-full bg-primary" aria-hidden />}
    </Link>
  );
}
