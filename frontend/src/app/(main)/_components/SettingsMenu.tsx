"use client";

import { useMutation, useQueryClient } from "@tanstack/react-query";
import { ChevronRight } from "lucide-react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { unregisterThisDevice } from "@/features/push-device";
import { errorMessage } from "@/shared/api/errors";
import { authApi } from "@/shared/auth/authApi";
import { routes } from "@/shared/config/routes";
import { BottomSheet } from "@/shared/ui/BottomSheet";
import { Button } from "@/shared/ui/Button";
import { Notice } from "@/shared/ui/display";

interface Row {
  label: string;
  desc: string;
  href: string | null;
}

const sections: { title: string; rows: Row[] }[] = [
  {
    title: "계정",
    rows: [
      { label: "프로필 편집", desc: "아이디 · 이름 · 소개 · 활동 지역", href: routes.editProfile() },
      { label: "로그인 수단 관리", desc: "카카오 · Google 계정 연결 · 해제", href: routes.loginMethods() },
      { label: "약관 및 동의 관리", desc: "필수 약관 확인 · 마케팅 수신 동의", href: routes.agreements() },
      { label: "차단한 계정", desc: "차단 목록 확인 · 차단 해제", href: routes.blockedUsers() },
    ],
  },
  {
    title: "알림",
    rows: [
      { label: "푸시 알림 설정", desc: "소셜 · 일정 · 혜택 알림", href: routes.notificationSettings() },
      { label: "디바이스 관리", desc: "푸시를 받는 기기 · 기기별 켜고 끄기", href: routes.devices() },
    ],
  },
  {
    title: "내 장소",
    rows: [
      { label: "내 태그", desc: "태그로 저장한 장소 찾기", href: routes.tags() },
      { label: "직접 등록한 장소", desc: "지도에서 직접 만든 장소 수정 · 삭제", href: routes.myPlaces() },
    ],
  },
  {
    title: "결제 · 크리에이터",
    rows: [
      { label: "구매 내역", desc: "구매한 컬렉션과 구매 당시 내용", href: routes.purchases() },
      { label: "크리에이터", desc: "신청 · 심사 결과 · 정산 계좌 · 수익", href: routes.creator() },
    ],
  },
  {
    title: "기타",
    rows: [
      { label: "문의하기", desc: "문의 접수 · 처리 상태 확인", href: routes.inquiries() },
      { label: "기본 공개 범위", desc: "새 게시물 · 컬렉션을 만들 때 처음 선택되는 값", href: routes.defaultVisibility() },
      { label: "위치 권한", desc: "권한 상태 · 지도를 열 때 내 위치로 이동", href: routes.locationSettings() },
    ],
  },
];

/** 계정 설정 목록: 설정 페이지와 프로필의 메뉴 패널이 함께 씁니다. */
export function SettingsMenu({ onNavigate }: { onNavigate?: () => void }) {
  const router = useRouter();
  const qc = useQueryClient();
  const [confirmAll, setConfirmAll] = useState(false);
  const leave = () => {
    setConfirmAll(false);
    onNavigate?.();
    router.replace(routes.start());
    // 다른 계정으로 다시 로그인했을 때 이전 계정의 응답이 보이지 않도록 캐시를 비웁니다.
    qc.clear();
  };
  const logout = useMutation({
    // 이 브라우저로 더는 푸시가 오지 않게 먼저 등록을 해제합니다(실패해도 로그아웃은 계속, #383)
    mutationFn: async () => {
      await unregisterThisDevice();
      await authApi.logout();
    },
    onSuccess: leave,
  });
  // 모든 기기에서 로그아웃(#554): 이 기기는 로그아웃과 같게 정리하고, 서버가 다른 기기의 세션까지 폐기합니다.
  const logoutAll = useMutation({
    mutationFn: async () => {
      await unregisterThisDevice();
      await authApi.logoutAll();
    },
    onSuccess: leave,
  });

  return (
    <>
      {sections.map((section) => (
        <section key={section.title} className="pt-3">
          <h3 className="px-5 pb-1 text-[12px] font-bold text-ink-faint">{section.title}</h3>
          <ul className="divide-y divide-line px-5">
            {section.rows.map((r) => {
              const body = (
                <>
                  <span className="min-w-0 flex-1">
                    <span className="block text-[15px] font-bold">{r.label}</span>
                    <span className="block text-[12px] text-ink-sub">{r.desc}</span>
                  </span>
                  {r.href ? <ChevronRight size={18} className="text-ink-faint" /> : <span className="text-[11px] text-ink-faint">준비 중</span>}
                </>
              );
              return (
                <li key={r.label}>
                  {r.href ? (
                    <Link href={r.href} onClick={onNavigate} className="flex min-h-16 items-center gap-3 py-3">
                      {body}
                    </Link>
                  ) : (
                    <div className="flex min-h-16 items-center gap-3 py-3" aria-disabled="true">
                      {body}
                    </div>
                  )}
                </li>
              );
            })}
          </ul>
        </section>
      ))}
      <div className="mt-4 flex flex-wrap items-center gap-x-4 gap-y-2 border-t border-line px-5 pt-4 pb-6 text-[13px]">
        <button type="button" onClick={() => logout.mutate()} disabled={logout.isPending} className="font-bold text-ink">
          {logout.isPending ? "로그아웃 중…" : "로그아웃"}
        </button>
        <span className="h-3 w-px bg-line" aria-hidden />
        <button type="button" onClick={() => setConfirmAll(true)} className="font-bold text-ink">
          모든 기기에서 로그아웃
        </button>
        <span className="h-3 w-px bg-line" aria-hidden />
        <Link href={routes.withdraw()} onClick={onNavigate} className="text-ink-faint">
          회원 탈퇴
        </Link>
      </div>

      <BottomSheet
        open={confirmAll}
        onClose={() => setConfirmAll(false)}
        dismissible={!logoutAll.isPending}
        title="모든 기기에서 로그아웃할까요?"
      >
        <div className="pb-[calc(12px+env(safe-area-inset-bottom))]">
          <p className="text-[14px] text-ink-sub">
            이 기기를 포함해 로그인된 모든 기기에서 로그아웃돼요. 다른 기기는 <b className="text-ink">최대 15분 안에</b> 로그아웃되고,
            다시 쓰려면 새로 로그인해야 해요.
          </p>
          {logoutAll.isError && <Notice tone="danger" className="mt-3">{errorMessage(logoutAll.error)}</Notice>}
          <div className="mt-5 grid grid-cols-2 gap-2">
            <Button variant="outline" block disabled={logoutAll.isPending} onClick={() => setConfirmAll(false)}>
              취소
            </Button>
            <Button variant="danger" block loading={logoutAll.isPending} onClick={() => logoutAll.mutate()}>
              로그아웃
            </Button>
          </div>
        </div>
      </BottomSheet>
    </>
  );
}
