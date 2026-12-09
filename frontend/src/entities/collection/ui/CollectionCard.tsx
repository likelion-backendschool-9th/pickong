import Link from "next/link";
import { routes } from "@/shared/config/routes";
import { visibilityLabel } from "@/shared/config/visibility";
import { formatWon } from "@/shared/lib/money";
import { Badge, Thumb } from "@/shared/ui/display";
import { ClosedLock } from "@/shared/ui/VisibilityIcon";
import type { Collection } from "../model";
import { paidRatingText, paidSalesText } from "./collectionCommerce";

/**
 * 컬렉션 목록 한 줄: 대표 이미지 · 이름 · 장소 수 · 공개 범위 (유료면 가격 · 잠금 · 구매함 표시)
 * href가 null이면 누를 수 없는 한 줄로 그립니다(순서 변경 중, #585).
 */
export function CollectionCard({ collection, href }: { collection: Collection; href?: string | null }) {
  const c = collection;
  const body = (
    <>
      <div className="relative shrink-0">
        <Thumb src={c.coverImageUrl} alt="" className="size-[72px] rounded-card" />
        {c.isLocked && (
          <span className="absolute inset-0 flex items-center justify-center rounded-card bg-black/35 text-white" aria-hidden>
            <ClosedLock size={20} strokeWidth={2.25} />
          </span>
        )}
      </div>
      <div className="min-w-0 flex-1">
        <div className="flex items-center gap-1.5">
          <span className="truncate text-[15px] font-bold">{c.title}</span>
          {c.price !== null && (c.isPurchased ? <Badge tone="neutral">구매함</Badge> : <Badge>{formatWon(c.price)}</Badge>)}
        </div>
        <div className="mt-1 text-[12px] text-ink-sub">
          {c.placeCount}곳 · {visibilityLabel(c.visibility)} · {c.price === null ? "무료" : "유료"}
          {c.isMine && c.price !== null && c.saleStatus && (
            <span> · {c.saleStatus === "ON_SALE" ? "판매 중" : "판매 중지"}</span>
          )}
        </div>
        {c.price !== null && (
          <div className="mt-1 text-[12px] text-ink-sub">
            {paidRatingText(c.ratingAverage, c.ratingCount)} · {paidSalesText(c.salesCount)}
          </div>
        )}
        {href !== null && (
          <div className="mt-1.5 text-[12px] font-bold text-primary-deep">{c.isLocked ? "미리보기 →" : "지도 보기 →"}</div>
        )}
      </div>
    </>
  );
  if (href === null) return <div className="flex items-center gap-4 py-3">{body}</div>;
  return (
    <Link href={href ?? routes.collection(c.id)} className="flex items-center gap-4 py-3 active:opacity-80">
      {body}
    </Link>
  );
}
