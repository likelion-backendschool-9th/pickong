"use client";

import { ChevronDown, ChevronUp, MapPin, Plus, StickyNote, Trash2 } from "lucide-react";
import { routes } from "@/shared/config/routes";
import { Button } from "@/shared/ui/Button";
import { Photo } from "@/shared/ui/display";
import { BottomCta, Screen, TopBar } from "@/shared/ui/layout";
import { allPhotos, MAX_PHOTOS, MAX_PLACES, type DraftStop } from "../_lib/draft";

/**
 * 지금까지 넣은 장소 목록 (#308). 장소를 하나 저장할 때마다 이 화면으로 돌아옴
 * [다음 장소 추가] → 사진 고르기 → 장소 추가하기를 반복하고, 이 순서가 게시물의 장소 순서. 줄을 누르면 고침
 */
export function PlacesStep({
  stops,
  onAdd,
  onEdit,
  onMove,
  onRemove,
  onNext,
}: {
  stops: DraftStop[];
  onAdd: () => void;
  onEdit: (stop: DraftStop) => void;
  onMove: (from: number, to: number) => void;
  onRemove: (key: string) => void;
  onNext: () => void;
}) {
  const photoCount = allPhotos(stops).length;
  const canAdd = stops.length < MAX_PLACES;

  return (
    <Screen>
      <TopBar title="새 게시물" backHref={routes.feed()} />
      <div className="px-5 pt-1">
        <p className="text-[15px] font-bold">넣은 장소 {stops.length}곳</p>
        <p className="mt-0.5 text-[12px] text-ink-sub">다른 장소도 다녀왔다면 이어서 사진을 고르고 장소를 넣어 주세요.</p>
      </div>

      {stops.length > 0 ? (
        <ol className="space-y-2 px-5 pt-4">
          {stops.map((s, i) => (
            <li key={s.key} className="flex items-stretch gap-2">
              <span className="mt-3 flex size-6 shrink-0 items-center justify-center rounded-full bg-primary text-[12px] font-bold text-on-primary">{i + 1}</span>
              <button
                type="button"
                onClick={() => onEdit(s)}
                aria-label={`${i + 1}번째 장소 ${s.place?.name ?? "장소 없음"} 고치기`}
                className="min-w-0 flex-1 rounded-card border border-line px-3 py-2.5 text-left active:bg-fill"
              >
                <div className="flex items-center gap-1 truncate text-[14px] font-bold">
                  <MapPin size={14} className="shrink-0 text-primary-deep" />
                  {s.place?.name ?? "장소 없음"}
                </div>
                <div className="mt-1.5 flex gap-1">
                  {s.photos.length ? (
                    s.photos.slice(0, 4).map((p) => (
                      <div key={p.key} className="relative size-10 overflow-hidden rounded-md bg-fill">
                        <Photo src={p.url} alt="" sizes="40px" />
                      </div>
                    ))
                  ) : (
                    <span className="flex h-10 items-center gap-1 rounded-md bg-warning-soft px-2 text-[11px] font-bold text-warning">
                      <StickyNote size={14} /> 사진 없음 · 본문이 메모지로 보여요
                    </span>
                  )}
                  {s.photos.length > 4 && <span className="self-center text-[12px] text-ink-faint">+{s.photos.length - 4}</span>}
                </div>
              </button>
              <div className="flex shrink-0 flex-col justify-center">
                <button type="button" aria-label="위로" disabled={i === 0} onClick={() => onMove(i, i - 1)} className="flex size-8 items-center justify-center text-ink-faint disabled:opacity-30">
                  <ChevronUp size={18} />
                </button>
                <button type="button" aria-label="빼기" onClick={() => onRemove(s.key)} className="flex size-8 items-center justify-center text-ink-faint">
                  <Trash2 size={16} />
                </button>
                <button type="button" aria-label="아래로" disabled={i === stops.length - 1} onClick={() => onMove(i, i + 1)} className="flex size-8 items-center justify-center text-ink-faint disabled:opacity-30">
                  <ChevronDown size={18} />
                </button>
              </div>
            </li>
          ))}
        </ol>
      ) : (
        <div className="px-5 pt-8 pb-2 text-center">
          <p className="text-[13px] text-ink-sub">아직 넣은 장소가 없어요.</p>
        </div>
      )}

      <div className="px-5 pt-3 pb-4">
        <Button variant="outline" block size="md" icon={<Plus size={16} />} disabled={!canAdd} onClick={onAdd}>
          {stops.length ? "다음 장소 추가 (사진 고르기)" : "장소 추가 (사진 고르기)"}
        </Button>
        <p className="mt-2 text-[12px] text-ink-faint">
          장소 {stops.length}/{MAX_PLACES}곳 · 사진 {photoCount}/{MAX_PHOTOS}장 (모든 장소 합쳐서)
        </p>
      </div>

      <BottomCta>
        <Button block onClick={onNext}>
          {stops.length ? "다음 · 본문 쓰기" : "장소 없이 글만 쓰기"}
        </Button>
      </BottomCta>
    </Screen>
  );
}
