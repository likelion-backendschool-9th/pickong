import { CheckCircle2, ChevronRight, Clock, Flag } from "lucide-react";
import Link from "next/link";
import type { SavedPlace } from "@/entities/place";
import { routes } from "@/shared/config/routes";
import { cn } from "@/shared/lib/cn";
import { submissionHint } from "../_lib/submissionHint";

const rowClass = "mt-2 flex items-center gap-2 rounded-control bg-soft px-3 py-2.5 text-[13px]";

/**
 * 지도 카드의 장소 제보 안내 (#517, #519). 제보할 수 있으면 제보 링크를, 이미 제보했으면 심사 상태를 보여 줍니다.
 * 반려면 사유를 두 줄까지 보여 주고, 전체 사유는 다시 제보하는 화면에 있습니다.
 * 공개 지도 장소나 남의 장소에는 나타나지 않습니다. 어떤 안내를 보일지는 `submissionHint`가 정합니다.
 */
export function SubmitPlaceHint({ saved }: { saved: SavedPlace }) {
  const hint = submissionHint(saved);
  if (hint === "submit") {
    return (
      <Link href={routes.submitPlace(saved.place.id)} className={cn(rowClass, "active:bg-selected")}>
        <Flag size={14} className="shrink-0 text-ink-sub" aria-hidden />
        <span className="min-w-0 flex-1 truncate text-ink-sub">나만 보는 장소예요</span>
        <span className="shrink-0 font-bold text-primary-deep">공개 지도에 제보하기</span>
        <ChevronRight size={16} className="shrink-0 text-primary-deep" aria-hidden />
      </Link>
    );
  }
  if (hint === "resubmit") {
    const reason = saved.submissionRejectReason;
    return (
      <Link href={routes.submitPlace(saved.place.id)}
        className="mt-2 block rounded-control bg-soft px-3 py-2.5 text-[13px] active:bg-selected">
        <span className="flex items-center gap-2">
          <Flag size={14} className="shrink-0 text-ink-sub" aria-hidden />
          <span className="min-w-0 flex-1 truncate font-bold text-ink">제보가 반려됐어요</span>
          <span className="shrink-0 font-bold text-primary-deep">다시 제보하기</span>
          <ChevronRight size={16} className="shrink-0 text-primary-deep" aria-hidden />
        </span>
        {reason && <span className="mt-1 line-clamp-2 pl-[22px] text-[12px] leading-snug text-ink-sub">사유: {reason}</span>}
      </Link>
    );
  }
  if (hint === "pending") {
    return (
      <p className={rowClass}>
        <Clock size={14} className="shrink-0 text-ink-sub" aria-hidden />
        <span className="shrink-0 font-bold text-ink">제보 검토 중이에요</span>
        <span className="min-w-0 flex-1 truncate text-right text-ink-faint">관리자가 확인하고 있어요</span>
      </p>
    );
  }
  if (hint === "approved") {
    return (
      <p className={rowClass}>
        <CheckCircle2 size={14} className="shrink-0 text-primary-deep" aria-hidden />
        <span className="min-w-0 flex-1 truncate text-ink">공개 지도에 등록된 장소예요</span>
      </p>
    );
  }
  return null;
}
