import type { Metadata } from "next";
import { routes } from "@/shared/config/routes";
import { connection } from "next/server";
import { mockOnlyApi } from "@/shared/config/mockOnlyApi.server";
import { TopBar } from "@/shared/ui/layout";
import { EarningsScreen } from "./EarningsScreen";

export const metadata: Metadata = { title: "수익 내역" };

export const instant = false;

export default async function EarningsPage() {
  await connection();
  if (!mockOnlyApi()) {
    return (
      <div className="pb-10">
        <TopBar title="수익 내역" backHref={routes.creator()} />
        <p className="px-5 pt-6 text-[14px] leading-relaxed text-ink-sub">수익과 정산은 아직 연결되지 않았어요.</p>
      </div>
    );
  }
  return <EarningsScreen />;
}
