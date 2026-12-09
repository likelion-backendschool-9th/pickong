"use client";

import { MapPinned, Search } from "lucide-react";
import { useMemo, useState } from "react";
import { useMyCollections } from "@/entities/collection";
import { categoryLabel, isSingleInitialConsonant, PLACE_SEARCH_TOO_SHORT_MESSAGE, usePlaceSearch, useSavedPlaces, type Place } from "@/entities/place";
import { CustomPlaceFlow } from "@/features/create-custom-place";
import { PlaceResultRow } from "@/features/place-search";
import { useDebounced } from "@/shared/lib/useDebounced";
import { BottomSheet } from "@/shared/ui/BottomSheet";
import { Tabs } from "@/shared/ui/controls";
import { Skeleton, Spinner } from "@/shared/ui/display";
import { Input } from "@/shared/ui/form";
import { pickableSavedPlaces, type PickerCollection } from "../_lib/placePicker";
import { PickerCollectionChips } from "./PickerCollectionChips";

type Source = "saved" | "all";

/**
 * 항목 하나에 붙일 장소 고르기 시트 (#308, #604)
 * - 내가 찜콩한 장소(처음 탭): 컬렉션 칩과 검색어로 저장 목록을 거름. 검색어 없이 전체일 때는 위에 최근 사용한 장소
 * - 전체 검색: 장소 검색(/places/search)
 * - 둘 다 없으면 아래의 ‘지도에서 직접 지정’. 사진 · 글을 이미 따로 받으므로 장소 설명 · 대표 사진 칸을 숨김
 */
export function PlacePickerSheet({
  open,
  title,
  recent,
  onSelect,
  onClose,
}: {
  open: boolean;
  title: string;
  recent: { place: Place; note: string }[];
  onSelect: (place: Place) => void;
  onClose: () => void;
}) {
  const [custom, setCustom] = useState(false);
  const close = () => {
    setCustom(false);
    onClose();
  };
  const choose = (place: Place) => {
    setCustom(false);
    onSelect(place);
  };

  return (
    <>
      <BottomSheet
        open={open && !custom}
        onClose={close}
        title={title}
        className="h-[85dvh]"
        footer={
          <button type="button" onClick={() => setCustom(true)} className="flex h-11 items-center gap-2 text-[14px] font-bold text-primary-deep">
            <MapPinned size={17} /> 지도에서 직접 지정 →
          </button>
        }
      >
        {/* 열 때마다 탭 · 검색어 · 컬렉션을 새로 시작합니다 */}
        {open && !custom && <PickerBody recent={recent} onSelect={choose} />}
      </BottomSheet>
      <BottomSheet open={open && custom} onClose={() => setCustom(false)} title="지도에서 직접 지정" className="h-[92dvh]">
        {open && custom && <CustomPlaceFlow hideDetails onCreated={choose} submitLabel="이 장소로" />}
      </BottomSheet>
    </>
  );
}

function PickerBody({ recent, onSelect }: { recent: { place: Place; note: string }[]; onSelect: (place: Place) => void }) {
  const [source, setSource] = useState<Source>("saved");
  const [query, setQuery] = useState("");
  const [collectionId, setCollectionId] = useState<PickerCollection>("ALL");
  const debounced = useDebounced(query.trim());
  const search = usePlaceSearch(source === "all" ? debounced : "");
  const { data: saved, isPending: savedPending } = useSavedPlaces();
  const { data: collections = [] } = useMyCollections();

  // 검색어 없이 전체를 볼 때만 최근 사용한 장소를 위에 두고, 아래 찜콩 목록에서는 뺍니다
  const showRecent = source === "saved" && !query.trim() && collectionId === "ALL" && recent.length > 0;
  const recentIds = useMemo(() => new Set(showRecent ? recent.map((r) => r.place.id) : []), [showRecent, recent]);
  const savedList = useMemo(
    () => pickableSavedPlaces(saved ?? [], collectionId, query, recentIds),
    [saved, collectionId, query, recentIds],
  );

  return (
    <div>
      <div className="sticky top-0 z-10 bg-bg">
        <div className="relative">
          <Search size={18} className="pointer-events-none absolute top-1/2 left-3.5 -translate-y-1/2 text-ink-faint" />
          <Input
            type="search"
            autoFocus
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder={source === "saved" ? "찜콩한 장소에서 찾기" : "장소 이름이나 지역 검색"}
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
            { value: "saved", label: `내가 찜콩한 장소${saved ? ` ${saved.length}` : ""}` },
            { value: "all", label: "전체 검색" },
          ]}
        />

        {source === "saved" && collections.length > 0 && (
          <PickerCollectionChips collections={collections} selectedId={collectionId} total={saved?.length} onSelect={setCollectionId} />
        )}
      </div>

      <div className="mt-1">
        {source === "saved" ? (
          savedPending ? (
            <Skeleton className="mt-3 h-40" />
          ) : (
            <>
              {showRecent && (
                <>
                  <h3 className="mt-2 mb-1 text-[13px] font-bold">최근 사용한 장소</h3>
                  {recent.map(({ place, note }) => (
                    <PlaceResultRow key={place.id} place={place} meta={note} onClick={() => onSelect(place)} />
                  ))}
                  {savedList.length > 0 && <h3 className="mt-3 mb-1 text-[13px] font-bold">찜콩한 장소</h3>}
                </>
              )}
              {savedList.map((place) => (
                <PlaceResultRow key={place.id} place={place} meta={placeMeta(place)} onClick={() => onSelect(place)} />
              ))}
              {savedList.length === 0 && !showRecent && (
                <p className="py-8 text-center text-[13px] text-ink-sub">{savedEmptyMessage(saved?.length ?? 0, query.trim(), collectionId)}</p>
              )}
            </>
          )
        ) : (
          <>
            {!debounced && <p className="py-8 text-center text-[13px] text-ink-sub">장소 이름이나 지역을 검색해 보세요.</p>}
            {isSingleInitialConsonant(debounced) && (
              <p className="py-8 text-center text-[13px] text-ink-sub">{PLACE_SEARCH_TOO_SHORT_MESSAGE}</p>
            )}
            {debounced && search.data && search.data.length === 0 && !search.isFetching && (
              <p className="py-8 text-center text-[13px] text-ink-sub">‘{debounced}’ 검색 결과가 없어요.</p>
            )}
            {debounced &&
              search.data?.map((place) => (
                <PlaceResultRow key={place.id} place={place} meta={placeMeta(place)} onClick={() => onSelect(place)} />
              ))}
          </>
        )}
      </div>
    </div>
  );
}

const placeMeta = (place: Place) => [place.region, categoryLabel(place.category)].filter(Boolean).join(" · ");

function savedEmptyMessage(savedCount: number, query: string, collectionId: PickerCollection) {
  if (savedCount === 0) return "아직 찜콩한 장소가 없어요. 전체 검색에서 찾아보세요.";
  if (query) return `‘${query}’에 맞는 찜콩한 장소가 없어요.`;
  return collectionId === "ALL" ? "찜콩한 장소가 없어요." : "이 컬렉션에 담긴 장소가 없어요.";
}
