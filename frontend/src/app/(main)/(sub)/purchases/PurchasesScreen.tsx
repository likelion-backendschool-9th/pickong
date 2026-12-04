"use client";

import { ReceiptText } from "lucide-react";
import Link from "next/link";
import { errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { formatDotDate } from "@/shared/lib/date";
import { formatWon } from "@/shared/lib/money";
import { Badge, EmptyState, ErrorState, Skeleton } from "@/shared/ui/display";
import { TopBar } from "@/shared/ui/layout";
import { usePurchases, type Purchase } from "./_api/purchaseApi";
import { PURCHASE_STATUS } from "./_lib/refund";

export function PurchasesScreen() {
  const { data, isPending, isError, error, refetch } = usePurchases();

  return (
    <div className="pb-10">
      <TopBar title="구매 내역" backHref={routes.settings()} />
      {isPending ? (
        <Skeleton className="m-5 h-40" />
      ) : isError ? (
        <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />
      ) : data.length === 0 ? (
        <EmptyState icon={<ReceiptText size={24} />} title="구매한 컬렉션이 없어요" description="크리에이터의 유료 컬렉션을 사면 여기에서 확인할 수 있어요." />
      ) : (
        <ul className="space-y-3 px-5 pt-1">
          {data.map((p) => (
            <li key={p.id}>
              <PurchaseCard p={p} />
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}

function PurchaseCard({ p }: { p: Purchase }) {
  const status = PURCHASE_STATUS[p.status];

  return (
    <Link href={routes.purchase(p.id)} className="block rounded-card border border-line p-4">
      <div className="flex items-center justify-between text-[12px] text-ink-sub">
        <span>{formatDotDate(p.purchasedAt)}</span>
        <Badge tone={status.tone}>{status.label}</Badge>
      </div>
      <p className="mt-3 truncate text-[15px] font-bold">{p.title ?? "제목을 확인할 수 없어요"}</p>
      <div className="mt-3 flex items-baseline justify-end border-t border-line pt-3">
        <span className="text-[16px] font-bold tabular-nums">{formatWon(p.amount)}</span>
      </div>
    </Link>
  );
}
