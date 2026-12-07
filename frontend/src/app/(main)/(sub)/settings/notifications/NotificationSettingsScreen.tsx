"use client";

import { useQueryClient } from "@tanstack/react-query";
import { ChevronRight } from "lucide-react";
import Link from "next/link";
import { ThisDevicePushCard } from "@/features/push-device";
import { errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { cn } from "@/shared/lib/cn";
import { Switch } from "@/shared/ui/controls";
import { ErrorState, Notice, SectionTitle, Skeleton } from "@/shared/ui/display";
import { TopBar } from "@/shared/ui/layout";
import { useToast } from "@/shared/ui/Toast";
import {
  accountKeys,
  useAgreements,
  useNotificationSettings,
  useSaveNotificationSettings,
  useUpdateAgreement,
  type NotificationItem,
  type NotificationSettings,
  type PlanReminderTime,
} from "../_api/accountApi";
import { hourLabel, PLAN_REMINDER_DAYS, PLAN_REMINDER_HOURS, planReminderDescription } from "./_lib/planReminderTime";

const SOCIAL_ITEMS: { key: NotificationItem; label: string; desc: string }[] = [
  { key: "like", label: "좋아요", desc: "내 게시물에 좋아요가 달리면" },
  { key: "comment", label: "댓글", desc: "내 게시물에 댓글 · 답글이 달리면" },
  { key: "follow", label: "새 팔로워", desc: "누군가 나를 팔로우하면" },
  { key: "message", label: "메시지", desc: "새 메시지 · 그룹 채팅" },
];

const SELECT =
  "h-10 rounded-control border border-transparent bg-soft px-3 text-[14px] text-ink outline-none focus:border-primary-deep/50";

export function NotificationSettingsScreen() {
  const { data, isPending, isError, error, refetch } = useNotificationSettings();
  const save = useSaveNotificationSettings();
  // 이벤트 · 혜택은 마케팅 정보 수신 동의 그 자체라 약관 동의 기록을 읽고 바꿉니다 (알림 설정 API에는 없음)
  const agreements = useAgreements();
  const updateAgreement = useUpdateAgreement();
  const toast = useToast();
  const qc = useQueryClient();
  const marketing = agreements.data?.find((a) => a.type === "MARKETING");

  if (isPending) return <Skeleton className="h-dvh rounded-none" />;
  if (isError) return <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />;

  const set = (next: Partial<NotificationSettings>) => save.mutate({ ...data, ...next });
  const setTime = (next: Partial<PlanReminderTime>) => set({ planReminderTime: { ...data.planReminderTime, ...next } });
  const off = !data.pushEnabled;

  return (
    <div className="pb-10">
      <TopBar title="푸시 알림 설정" backHref={routes.settings()} />
      <div className="px-5 pt-2">
        <div className="flex items-center gap-3 rounded-card bg-soft px-4 py-4">
          <div className="min-w-0 flex-1">
            <p className="text-[15px] font-bold">푸시 알림 받기</p>
            <p className="mt-0.5 text-[12px] text-ink-sub">끄면 아래 항목과 상관없이 푸시를 보내지 않아요</p>
          </div>
          <Switch label="푸시 알림 받기" hideLabel checked={data.pushEnabled} onChange={(pushEnabled) => set({ pushEnabled })} />
        </div>

        <div className="mt-3">
          <ThisDevicePushCard onRegistered={() => qc.invalidateQueries({ queryKey: accountKeys.devices })} />
        </div>

        <section className="mt-6">
          <SectionTitle className="mb-1">소셜</SectionTitle>
          <ul className={cn("divide-y divide-line", off && "opacity-50")}>
            {SOCIAL_ITEMS.map((item) => (
              <li key={item.key} className="flex min-h-14 items-center gap-3 py-2.5">
                <div className="min-w-0 flex-1">
                  <p className="text-[14px] font-bold">{item.label}</p>
                  <p className="text-[12px] text-ink-sub">{item.desc}</p>
                </div>
                <Switch
                  label={item.label}
                  hideLabel
                  checked={data.items[item.key]}
                  onChange={(v) => set({ items: { ...data.items, [item.key]: v } })}
                />
              </li>
            ))}
          </ul>
        </section>

        <section className="mt-6">
          <SectionTitle className="mb-1">일정</SectionTitle>
          <ul className="divide-y divide-line">
            <li className={cn("flex min-h-14 items-center gap-3 py-2.5", off && "opacity-50")}>
              <div className="min-w-0 flex-1">
                <p className="text-[14px] font-bold">일정 알림</p>
                <p className="text-[12px] text-ink-sub">{planReminderDescription(data.planReminderTime)}</p>
              </div>
              <Switch
                label="일정 알림"
                hideLabel
                checked={data.items.planReminder}
                onChange={(planReminder) => set({ items: { ...data.items, planReminder } })}
              />
            </li>
            {/* 시각은 알림 목록에 남는 때이기도 해서, 푸시를 꺼도 흐리게 하지 않음 */}
            <li className="flex min-h-14 items-center gap-3 py-2.5">
              <div className="min-w-0 flex-1">
                <p className="text-[14px] font-bold">알림 시각</p>
                <p className="text-[12px] text-ink-sub">알림 목록에도 이 시각에 남아요</p>
              </div>
              <select
                aria-label="일정 알림 받을 날"
                className={SELECT}
                value={data.planReminderTime.day}
                onChange={(e) => setTime({ day: e.target.value as PlanReminderTime["day"] })}
              >
                {PLAN_REMINDER_DAYS.map((d) => (
                  <option key={d.value} value={d.value}>
                    {d.label}
                  </option>
                ))}
              </select>
              <select
                aria-label="일정 알림 받을 시각"
                className={SELECT}
                value={data.planReminderTime.hour}
                onChange={(e) => setTime({ hour: Number(e.target.value) })}
              >
                {PLAN_REMINDER_HOURS.map((h) => (
                  <option key={h} value={h}>
                    {hourLabel(h)}
                  </option>
                ))}
              </select>
            </li>
          </ul>
        </section>

        <section className="mt-6">
          <SectionTitle className="mb-1">혜택</SectionTitle>
          <div className={cn("flex min-h-14 items-center gap-3 py-2.5", off && "opacity-50")}>
            <div className="min-w-0 flex-1">
              <p className="text-[14px] font-bold">이벤트 · 혜택</p>
              <p className="text-[12px] text-ink-sub">마케팅 정보 수신 동의와 같은 설정이에요</p>
            </div>
            {marketing ? (
              <Switch
                label="이벤트 · 혜택"
                hideLabel
                checked={marketing.agreed}
                disabled={updateAgreement.isPending} // 요청 중에는 막아 동의 · 철회 요청이 겹치지 않게
                onChange={(agreed) =>
                  updateAgreement.mutate(
                    { type: "MARKETING", agreed },
                    { onSuccess: () => toast({ message: agreed ? "마케팅 정보 수신에 동의했어요" : "마케팅 정보 수신 동의를 철회했어요" }) },
                  )
                }
              />
            ) : agreements.isPending ? (
              <Skeleton className="h-7 w-12 rounded-full" />
            ) : (
              <Link href={routes.agreements()} className="text-[13px] font-bold text-ink-sub">
                동의 관리에서 바꾸기
              </Link>
            )}
          </div>
          {updateAgreement.isError && <Notice tone="danger" className="mt-2">{errorMessage(updateAgreement.error)}</Notice>}
        </section>

        {save.isError && <Notice tone="danger" className="mt-4">{errorMessage(save.error)}</Notice>}

        <Link href={routes.devices()} className="mt-8 flex items-center justify-between rounded-card border border-line px-4 py-3.5">
          <span>
            <span className="block text-[14px] font-bold">기기별 알림 관리</span>
            <span className="block text-[12px] text-ink-sub">푸시를 받는 기기마다 켜고 끌 수 있어요</span>
          </span>
          <ChevronRight size={18} className="text-ink-faint" />
        </Link>
      </div>
    </div>
  );
}
