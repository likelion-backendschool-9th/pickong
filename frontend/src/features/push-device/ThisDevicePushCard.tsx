"use client";

import { useMutation } from "@tanstack/react-query";
import { useState, useSyncExternalStore } from "react";
import { errorMessage } from "@/shared/api/errors";
import { pushPermission, pushSupport } from "@/shared/push";
import { Button } from "@/shared/ui/Button";
import { Notice } from "@/shared/ui/display";
import { useToast } from "@/shared/ui/Toast";
import { pushCardState, type PushCardState } from "./pushCardState";
import { enablePushOnThisDevice } from "./pushDevice";
import { thisDeviceId } from "./thisDevice";

const TEXT: Record<PushCardState, { title: string; desc: string }> = {
  on: { title: "이 기기에서 알림을 받고 있어요", desc: "기기마다 끄거나 지우려면 디바이스 관리에서 바꿔요" },
  off: { title: "이 기기에서 알림 받기", desc: "앱을 닫아 두어도 새 소식을 알려 드려요" },
  denied: { title: "브라우저에서 알림을 막아 두었어요", desc: "주소창의 사이트 설정에서 알림을 허용한 뒤 다시 열어 주세요" },
  "needs-install": { title: "홈 화면에 추가하면 알림을 받을 수 있어요", desc: "Safari 공유 버튼 → '홈 화면에 추가' 후 추가한 앱에서 켜 주세요" },
  unsupported: { title: "이 브라우저에서는 알림을 받을 수 없어요", desc: "Chrome · Edge · Safari 최신 버전에서 열어 주세요" },
};

// 서버 렌더링 때는 브라우저 상태를 알 수 없어 '받을 수 없음'으로 그렸다가 화면에서 다시 읽습니다
const noop = () => () => {};

/**
 * 푸시 설정 화면의 '이 기기' 카드: 이 브라우저를 푸시 받을 기기로 등록합니다(common 5.20).
 * 권한은 이 버튼을 눌렀을 때만 묻습니다(처음 접속 때 자동으로 묻지 않음).
 *
 * @param onRegistered 등록한 뒤 (기기 목록 캐시를 새로 고치는 등)
 */
export function ThisDevicePushCard({ onRegistered }: { onRegistered?: () => void }) {
  const toast = useToast();
  const support = useSyncExternalStore(noop, pushSupport, () => "unsupported" as const);
  const initialPermission = useSyncExternalStore(noop, pushPermission, () => "default" as const);
  const initialRegistered = useSyncExternalStore(noop, () => thisDeviceId() !== null, () => false);
  // 버튼으로 바꾼 뒤의 상태 (외부 저장소는 바뀌어도 알려 주지 않으므로 화면에서 들고 있음)
  const [changed, setChanged] = useState<{ permission: NotificationPermission; registered: boolean } | null>(null);
  const permission = changed?.permission ?? initialPermission;
  const registered = changed?.registered ?? initialRegistered;

  const enable = useMutation({
    mutationFn: enablePushOnThisDevice,
    onSuccess: (id) => {
      setChanged({ permission: pushPermission(), registered: id !== null });
      if (id) {
        toast({ message: "이 기기에서 알림을 받아요" });
        onRegistered?.();
      }
    },
  });

  const state = pushCardState(support, permission, registered);
  const text = TEXT[state];

  return (
    <div className="rounded-card border border-line px-4 py-3.5">
      <div className="flex items-center gap-3">
        <div className="min-w-0 flex-1">
          <p className="text-[14px] font-bold">{text.title}</p>
          <p className="mt-0.5 text-[12px] text-ink-sub">{text.desc}</p>
        </div>
        {state === "off" && (
          <Button size="sm" loading={enable.isPending} onClick={() => enable.mutate()}>
            켜기
          </Button>
        )}
      </div>
      {enable.isError && <Notice tone="danger" className="mt-2">{errorMessage(enable.error)}</Notice>}
    </div>
  );
}
