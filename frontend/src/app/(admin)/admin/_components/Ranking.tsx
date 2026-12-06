import Link from "next/link";
import { routes } from "@/shared/config/routes";
import { cn } from "@/shared/lib/cn";
import { Thumb } from "@/shared/ui/display";
import type { ContentPerformance } from "../_api/operationsApi";

const SHOWN = 5;

/** 1~3위는 색으로 구분 */
function Rank({ index }: { index: number }) {
  return (
    <span className={cn("flex size-6 shrink-0 items-center justify-center rounded-full text-[12px] font-bold tabular-nums",
      index < 3 ? "bg-admin-gauge text-white" : "bg-fill text-ink-faint")}>
      {index + 1}
    </span>
  );
}

function Empty({ failed }: { failed: boolean }) {
  return <p className="border-t border-line px-5 py-10 text-center text-[13px] text-ink-faint">{failed ? "확인 불가" : "아직 데이터가 없어요"}</p>;
}

export function TopFeeds({ feeds, failed }: { feeds?: ContentPerformance["feeds"]; failed: boolean }) {
  if (!feeds || feeds.length === 0) return <Empty failed={failed} />;
  return (
    <ol>
      {feeds.slice(0, SHOWN).map((feed, i) => (
        <li key={feed.id} className="border-t border-line">
          <Link href={routes.post(feed.id)} target="_blank" className="flex items-center gap-3 px-5 py-3 hover:bg-fill">
            <Rank index={i} />
            <Thumb src={feed.imageUrl} alt="" className="size-12" />
            <span className="min-w-0 flex-1">
              <span className="block truncate text-[13px] font-medium">{feed.title || "(본문 없음)"}</span>
              <span className="block truncate text-[12px] text-ink-faint">@{feed.authorUsername}</span>
            </span>
            <span className="shrink-0 text-right text-[12px] text-ink-faint tabular-nums">
              <b className="block text-[14px] text-ink">{(feed.likes + feed.bookmarks + feed.comments).toLocaleString()}</b>
              반응
            </span>
          </Link>
        </li>
      ))}
    </ol>
  );
}

export function TopPlaces({ places, failed }: { places?: ContentPerformance["places"]; failed: boolean }) {
  if (!places || places.length === 0) return <Empty failed={failed} />;
  return (
    <ol>
      {places.slice(0, SHOWN).map((place, i) => (
        <li key={`${place.name}-${i}`} className="flex items-center gap-3 border-t border-line px-5 py-3">
          <Rank index={i} />
          <Thumb src={place.imageUrl} alt="" className="size-12" />
          <span className="min-w-0 flex-1">
            <span className="block truncate text-[13px] font-medium">{place.name}</span>
            <span className="block truncate text-[12px] text-ink-faint">{place.region ?? "지역 미정"}</span>
          </span>
          <span className="shrink-0 text-right text-[12px] text-ink-faint tabular-nums">
            <b className="block text-[14px] text-ink">{place.saves.toLocaleString()}</b>
            저장
          </span>
        </li>
      ))}
    </ol>
  );
}
