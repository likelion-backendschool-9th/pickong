"use client";

import { Search } from "lucide-react";
import { useMemo, useState } from "react";
import { categoryLabel, isSingleInitialConsonant, PLACE_SEARCH_TOO_SHORT_MESSAGE, usePlaceSearch, useSavedPlaces, type Place } from "@/entities/place";
import { cn } from "@/shared/lib/cn";
import { useDebounced } from "@/shared/lib/useDebounced";
import { BottomSheet } from "@/shared/ui/BottomSheet";
import { Button } from "@/shared/ui/Button";
import { CheckMark, Tabs } from "@/shared/ui/controls";
import { Skeleton, Spinner } from "@/shared/ui/display";
import { Input } from "@/shared/ui/form";
import { matchPlaces } from "./matchPlaces";

type Source = "all" | "saved";

interface PlaceMultiPickerSheetProps {
  open: boolean;
  onClose: () => void;
  /** 고른 장소들 (체크한 순서대로) */
  onConfirm: (places: Place[]) => void;
  title: string;
  description?: string;
  /** 이미 넣은 장소. 목록에 ‘추가됨’으로 보이고 고를 수 없습니다. */
  excludeIds?: ReadonlySet<string>;
  /** 확인 버튼 문구. 고른 수를 받습니다. 기본 "N곳 추가" */
  confirmLabel?: (count: number) => string;
}

/**
 * 장소 여러 곳을 체크해서 한 번에 고르는 시트. 검색창 아래에서 ‘전체 검색’과 ‘내가 저장한 장소’를 오갑니다.
 * - 전체 검색: 검색어로 장소 검색(/places/search)
 * - 내가 저장한 장소: 내 지도에 저장한 장소 전체. 검색어가 있으면 이름 · 지역 · 주소로 거릅니다
 * 탭을 바꿔도 체크한 장소는 유지됩니다.
 */
export function PlaceMultiPickerSheet(props: PlaceMultiPickerSheetProps) {
  // 닫으면 내용을 지워서, 열 때마다 검색어 · 체크를 새로 시작합니다
  return props.open ? <PickerSheet {...props} /> : null;
}

const NO_IDS: ReadonlySet<string> = new Set();

function PickerSheet({
  onClose,
  onConfirm,
  title,
  description,
  excludeIds = NO_IDS,
  confirmLabel = (count) => `${count}곳 추가`,
}: PlaceMultiPickerSheetProps) {
  // 처음에는 '내가 저장한 장소' 탭: 일정은 내 지도에서 고르는 경우가 많고, 장소 검색(/places/search)은 아직 백엔드가 없어
  // 실제 백엔드로 연결하면 '전체 검색'에서 고른 장소는 404가 납니다.
  const [source, setSource] = useState<Source>("saved");
  const [query, setQuery] = useState("");
  const [picked, setPicked] = useState<Place[]>([]);
  const debounced = useDebounced(query.trim());
  const search = usePlaceSearch(source === "all" ? debounced : "");
  const { data: saved, isPending: savedPending } = useSavedPlaces();
  const savedPlaces = useMemo(() => (saved ?? []).map((s) => s.place), [saved]);

  const isPicked = (id: string) => picked.some((p) => p.id === id);
  const toggle = (place: Place) =>
    setPicked((list) => (list.some((p) => p.id === place.id) ? list.filter((p) => p.id !== place.id) : [...list, place]));

  const list = source === "saved" ? matchPlaces(savedPlaces, query) : debounced ? (search.data ?? []) : [];

  return (
    <BottomSheet
      open
      onClose={onClose}
      title={title}
      description={description}
      className="h-[85dvh]"
      footer={
        <Button block disabled={picked.length === 0} onClick={() => onConfirm(picked)}>
          {picked.length === 0 ? "장소를 골라 주세요" : confirmLabel(picked.length)}
        </Button>
      }
    >
      <div className="sticky top-0 z-10 bg-bg">
        <div className="relative">
          <Search size={18} className="pointer-events-none absolute top-1/2 left-3.5 -translate-y-1/2 text-ink-faint" />
          <Input
            type="search"
            autoFocus
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder={source === "saved" ? "저장한 장소에서 찾기" : "장소 이름이나 지역 검색"}
            aria-label="장소 검색"
            className="pl-10"
          />
          {source === "all" && search.isFetching && <Spinner className="absolute top-1/2 right-3.5 size-4 -translate-y-1/2" />}
        </div>

        <Tabs
          size="sm"
          className="mt-2 border-b border-line"
          value={source}
          onChange={setSource}
          items={[
            { value: "all", label: "전체 검색" },
            { value: "saved", label: `내가 저장한 장소${saved ? ` ${saved.length}` : ""}` },
          ]}
        />
      </div>

      <div className="mt-1">
        {source === "saved" && savedPending ? (
          <Skeleton className="mt-3 h-40" />
        ) : list.length === 0 ? (
          <p className="py-8 text-center text-[13px] text-ink-sub">
            {emptyMessage(source, source === "saved" ? query.trim() : debounced, savedPlaces.length, search.isFetching)}
          </p>
        ) : (
          <ul className="divide-y divide-line">
            {list.map((place) => {
              const added = excludeIds.has(place.id);
              const checked = added || isPicked(place.id);
              return (
                <li key={place.id}>
                  <button
                    type="button"
                    role="checkbox"
                    aria-checked={checked}
                    disabled={added}
                    onClick={() => toggle(place)}
                    className="flex min-h-14 w-full items-center gap-3 py-2 text-left active:bg-fill disabled:active:bg-transparent"
                  >
                    <CheckMark checked={checked} disabled={added} round />
                    <span className="min-w-0 flex-1">
                      <span className={cn("block truncate text-[14px] font-bold", added && "text-ink-faint")}>{place.name}</span>
                      <span className="block truncate text-[12px] text-ink-sub">
                        {[place.region, categoryLabel(place.category)].filter(Boolean).join(" · ")}
                      </span>
                    </span>
                    {added && <span className="shrink-0 text-[12px] text-ink-faint">추가됨</span>}
                  </button>
                </li>
              );
            })}
          </ul>
        )}
      </div>
    </BottomSheet>
  );
}

function emptyMessage(source: Source, query: string, savedCount: number, fetching: boolean) {
  if (source === "saved") return savedCount === 0 ? "내 지도에 저장한 장소가 없어요." : `‘${query}’에 맞는 저장한 장소가 없어요.`;
  if (!query) return "장소 이름이나 지역을 검색해 보세요.";
  // 자음 한 글자(ㅂ)는 요청하지 않습니다 (#432)
  if (isSingleInitialConsonant(query)) return `${PLACE_SEARCH_TOO_SHORT_MESSAGE}.`;
  return fetching ? "찾는 중…" : `‘${query}’ 검색 결과가 없어요.`;
}
