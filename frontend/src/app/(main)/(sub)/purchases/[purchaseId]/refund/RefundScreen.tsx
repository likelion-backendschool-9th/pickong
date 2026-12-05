"use client";

import { routes } from "@/shared/config/routes";
import { ErrorState } from "@/shared/ui/display";
import { Screen, TopBar } from "@/shared/ui/layout";

/** 환불 신청 API가 없으므로 신청 폼을 백엔드에 연결하지 않습니다. */
export function RefundScreen() {
  return (
    <Screen>
      <TopBar title="환불 신청" backHref={routes.purchases()} />
      <ErrorState message="환불 신청은 아직 연결되지 않았어요. 구매 내역에서 구매 기록만 확인할 수 있어요." />
    </Screen>
  );
}
