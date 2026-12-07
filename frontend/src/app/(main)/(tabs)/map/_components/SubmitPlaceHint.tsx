import { ChevronRight, Flag } from "lucide-react";
import Link from "next/link";
import type { SavedPlace } from "@/entities/place";
import { routes } from "@/shared/config/routes";
import { isUuid } from "@/shared/lib/uuid";

/**
 * 지도 카드의 장소 제보 진입점 (#517). 서버가 제보할 수 있다고 계산한 장소(`canSubmitPlace`)에만 보입니다.
 * 본인이 만든 비공개 장소이고 대기 · 승인된 제보가 없을 때라, 공개 지도 장소에는 나타나지 않습니다.
 */
export function SubmitPlaceHint({ saved }: { saved: SavedPlace }) {
  if (!saved.canSubmitPlace || !isUuid(saved.place.id)) return null;
  return (
    <Link
      href={routes.submitPlace(saved.place.id)}
      className="mt-2 flex items-center gap-2 rounded-control bg-soft px-3 py-2.5 text-[13px] active:bg-selected"
    >
      <Flag size={14} className="shrink-0 text-ink-sub" aria-hidden />
      <span className="min-w-0 flex-1 truncate text-ink-sub">나만 보는 장소예요</span>
      <span className="shrink-0 font-bold text-primary-deep">공개 지도에 제보하기</span>
      <ChevronRight size={16} className="shrink-0 text-primary-deep" aria-hidden />
    </Link>
  );
}
