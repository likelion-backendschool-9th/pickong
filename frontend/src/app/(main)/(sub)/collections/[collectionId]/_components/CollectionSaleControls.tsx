"use client";

import Link from "next/link";
import { useUpdateCollection, type CollectionDetail } from "@/entities/collection";
import { useCreatorQualification } from "@/entities/user";
import { ApiError, errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { formatWon } from "@/shared/lib/money";
import { Button } from "@/shared/ui/Button";
import { Badge, Notice } from "@/shared/ui/display";

export function CollectionSaleControls({ collection }: { collection: CollectionDetail }) {
  const qualification = useCreatorQualification();
  const update = useUpdateCollection(collection.id);
  const selling = collection.saleStatus === "ON_SALE";
  const approved = qualification.isSuccess && qualification.data.status === "APPROVED";

  return (
    <section className="mt-4 rounded-card border border-line p-3" aria-label="판매 상태">
      <div className="flex items-center justify-between gap-3">
        <div className="flex flex-wrap items-center gap-2">
          <Badge tone={selling ? "lime" : "neutral"}>{selling ? "판매 중" : "판매 중지"}</Badge>
          <span className="text-sm font-semibold">{formatWon(collection.price ?? 0)}</span>
        </div>
        <Button
          size="sm" variant="outline" loading={update.isPending}
          disabled={update.isPending || (!selling && !approved)}
          onClick={() => update.mutate({ saleStatus: selling ? "PAUSED" : "ON_SALE" })}
        >
          {selling ? "판매 중지" : "판매 시작·재개"}
        </Button>
      </div>
      <p className="mt-2 text-xs text-ink-sub">
        {selling ? "구매 기능을 준비하고 있어요." : "공개 장소가 3곳 이상이면 판매를 시작할 수 있어요."}
      </p>
      <Link href={routes.collectionVersions(collection.id)} className="mt-2 inline-block text-xs font-bold underline">
        판매 버전 보기
      </Link>
      {qualification.isError && (
        <button type="button" className="mt-2 text-xs underline" onClick={() => void qualification.refetch()}>
          판매 자격 다시 확인
        </button>
      )}
      {update.isError && (
        <Notice tone="danger" className="mt-2">
          {update.error instanceof ApiError && update.error.code === "COLLECTION_NOT_READY_FOR_SALE"
            ? "공개로 볼 수 있는 장소를 3곳 이상 담아 주세요."
            : errorMessage(update.error)}
        </Notice>
      )}
    </section>
  );
}
