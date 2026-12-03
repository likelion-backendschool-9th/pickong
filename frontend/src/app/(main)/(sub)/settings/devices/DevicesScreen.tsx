"use client";

import { Globe, Smartphone, Tablet } from "lucide-react";
import { useState, useSyncExternalStore } from "react";
import { optOutThisDevice, thisDeviceId } from "@/features/push-device";
import { errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { formatRelative } from "@/shared/lib/date";
import { BottomSheet } from "@/shared/ui/BottomSheet";
import { Button } from "@/shared/ui/Button";
import { Switch } from "@/shared/ui/controls";
import { Badge, EmptyState, ErrorState, Notice, Skeleton } from "@/shared/ui/display";
import { TopBar } from "@/shared/ui/layout";
import { useToast } from "@/shared/ui/Toast";
import { useDevices, useRemoveDevice, useUpdateDevice, type Device } from "../_api/accountApi";

const PLATFORM: Record<Device["platform"], { label: string; icon: typeof Smartphone }> = {
  IOS: { label: "iOS 앱", icon: Smartphone },
  ANDROID: { label: "Android 앱", icon: Tablet },
  WEB: { label: "웹 브라우저", icon: Globe },
};

const noop = () => () => {};

/** 푸시를 받는 기기 목록: 기기별 푸시 켬/끔, 목록에서 빼기(등록 해제) (common 5.21) */
export function DevicesScreen() {
  const { data, isPending, isError, error, refetch } = useDevices();
  const update = useUpdateDevice();
  const remove = useRemoveDevice();
  const toast = useToast();
  const [target, setTarget] = useState<Device | null>(null);
  // 서버는 어느 기기가 요청했는지 모르므로 이 브라우저가 기억한 등록 id와 비교합니다
  const currentId = useSyncExternalStore(noop, thisDeviceId, () => null);

  return (
    <div>
      <TopBar title="디바이스 관리" backHref={routes.settings()} />
      <p className="px-5 pt-1 pb-3 text-[13px] text-ink-sub">푸시 알림을 받는 기기예요. 모르는 기기가 있으면 목록에서 빼 주세요.</p>
      {isPending ? (
        <Skeleton className="mx-5 h-40" />
      ) : isError ? (
        <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />
      ) : data.length === 0 ? (
        <EmptyState title="푸시를 받는 기기가 없어요" description="푸시 알림 설정에서 이 기기의 알림을 켤 수 있어요" />
      ) : (
        <ul className="divide-y divide-line px-5">
          {data.map((d) => {
            const { label, icon: Icon } = PLATFORM[d.platform];
            const current = d.id === currentId;
            return (
              <li key={d.id} className="py-4">
                <div className="flex items-start gap-3">
                  <span className="flex size-10 shrink-0 items-center justify-center rounded-full bg-soft text-primary-deep">
                    <Icon size={19} aria-hidden />
                  </span>
                  <div className="min-w-0 flex-1">
                    <div className="flex items-center gap-1.5">
                      <span className="truncate text-[15px] font-bold">{d.name}</span>
                      {current && <Badge>이 기기</Badge>}
                    </div>
                    <p className="mt-0.5 text-[12px] text-ink-sub">
                      {label} · {formatRelative(d.lastActiveAt)} 사용
                    </p>
                  </div>
                  <Switch
                    label="푸시"
                    checked={d.pushEnabled}
                    onChange={(pushEnabled) => update.mutate({ id: d.id, pushEnabled })}
                  />
                </div>
                <button type="button" onClick={() => setTarget(d)} className="mt-2 ml-[52px] text-[13px] font-medium text-danger">
                  목록에서 빼기
                </button>
              </li>
            );
          })}
        </ul>
      )}
      {update.isError && <Notice tone="danger" className="mx-5 mt-3">{errorMessage(update.error)}</Notice>}

      <BottomSheet open={!!target} onClose={() => setTarget(null)} title="이 기기를 목록에서 뺄까요?">
        {target && (
          <div className="pb-[calc(12px+env(safe-area-inset-bottom))]">
            <p className="text-[14px] text-ink-sub">
              {target.id === currentId ? (
                <>
                  <b className="text-ink">이 기기</b>로는 더 이상 푸시 알림을 보내지 않아요. 알림 설정의 ‘이 기기’ 카드에서 다시 켜면 받을 수 있어요.
                </>
              ) : (
                <>
                  <b className="text-ink">{target.name}</b>로는 지금부터 푸시 알림을 보내지 않아요. 다만 그 기기에서 알림을 허용한 채 Pickong을 다시 열면
                  다시 등록돼요. 계속 받지 않으려면 빼는 대신 스위치를 꺼 주세요.
                </>
              )}
            </p>
            {remove.isError && <Notice tone="danger" className="mt-3">{errorMessage(remove.error)}</Notice>}
            <div className="mt-5 grid grid-cols-2 gap-2">
              <Button variant="outline" block onClick={() => setTarget(null)}>
                취소
              </Button>
              <Button
                variant="danger"
                block
                loading={remove.isPending}
                onClick={() =>
                  remove.mutate(target.id, {
                    onSuccess: () => {
                      // 이 브라우저를 뺐으면 기억한 등록 id를 지우고, 앱을 열 때 자동으로 다시 등록하지 않게 함 ('이 기기' 카드에서 다시 켜면 새로 등록)
                      if (target.id === currentId) optOutThisDevice();
                      toast({ message: `${target.name}을 목록에서 뺐어요` });
                      setTarget(null);
                    },
                  })
                }
              >
                빼기
              </Button>
            </div>
          </div>
        )}
      </BottomSheet>
    </div>
  );
}
