import type { Metadata } from "next";
import { routes } from "@/shared/config/routes";
import { connection } from "next/server";
import { mockOnlyApi } from "@/shared/config/mockOnlyApi.server";
import { TopBar } from "@/shared/ui/layout";
import { PayoutAccountScreen } from "./PayoutAccountScreen";

export const metadata: Metadata = { title: "정산 계좌" };

export const instant = false;

export default async function PayoutAccountPage() {
  await connection();
  if (!mockOnlyApi()) {
    return (
      <div className="pb-10">
        <TopBar title="정산 계좌" backHref={routes.creator()} />
        <p className="px-5 pt-6 text-[14px] leading-relaxed text-ink-sub">계좌 등록은 아직 연결되지 않았어요.</p>
      </div>
    );
  }
  return <PayoutAccountScreen />;
}
