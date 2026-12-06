"use client";

import { useState } from "react";
import { useAddCollectionPlaces } from "@/entities/collection";
import { PlaceListItem, useSavedPlaces } from "@/entities/place";
import { errorMessage } from "@/shared/api/errors";
import { BottomSheet } from "@/shared/ui/BottomSheet";
import { Button } from "@/shared/ui/Button";
import { CheckMark } from "@/shared/ui/controls";
import { EmptyState, Notice, Skeleton } from "@/shared/ui/display";
import { SearchInput } from "@/shared/ui/form";
import { useToast } from "@/shared/ui/Toast";
import { addablePlaces, MAX_PLACES_PER_ADD } from "../_lib/addablePlaces";

interface AddPlacesSheetProps {
  open: boolean;
  onClose: () => void;
  collectionId: string;
  /** 이미 담긴 장소 id (목록에서 뺌) */
  placeIds: string[];
}

/** 컬렉션 상세의 "장소 추가": 내 지도에 저장한 장소 중에서 골라 담습니다 (POST /collections/{id}/items, #146). */
export function AddPlacesSheet({ open, onClose, collectionId, placeIds }: AddPlacesSheetProps) {
  // 열 때마다 고른 장소 · 검색어를 비우려고 닫혀 있으면 내용을 그리지 않음
  return (
    <BottomSheet open={open} onClose={onClose} title="장소 추가">
      {open && <AddPlacesForm onClose={onClose} collectionId={collectionId} placeIds={placeIds} />}
    </BottomSheet>
  );
}

function AddPlacesForm({ onClose, collectionId, placeIds }: Omit<AddPlacesSheetProps, "open">) {
  const { data, isPending, isError, error } = useSavedPlaces();
  const add = useAddCollectionPlaces(collectionId);
  const toast = useToast();
  const [query, setQuery] = useState("");
  const [selected, setSelected] = useState<string[]>([]);

  const toggle = (placeId: string) =>
    setSelected((list) => (list.includes(placeId) ? list.filter((id) => id !== placeId) : [...list, placeId]));
  const tooMany = selected.length > MAX_PLACES_PER_ADD;

  const submit = () =>
    add.mutate(selected, {
      onSuccess: () => {
        toast({ message: `${selected.length}곳을 담았어요` });
        onClose();
      },
    });

  if (isPending) return <Skeleton className="mb-4 h-40" />;
  if (isError) return <Notice tone="danger" className="mb-4">{errorMessage(error)}</Notice>;

  const candidates = addablePlaces(data, new Set(placeIds), query);
  const hasAddable = addablePlaces(data, new Set(placeIds), "").length > 0;

  return (
    <div className="pb-3">
      {!hasAddable ? (
        <EmptyState
          title={data.length === 0 ? "아직 저장한 장소가 없어요" : "저장한 장소를 모두 담았어요"}
          description={data.length === 0 ? "지도에서 장소를 찜콩하면 여기에서 고를 수 있어요." : undefined}
          className="py-8"
        />
      ) : (
        <>
          <p className="text-[12px] text-ink-faint">내 지도에 저장한 장소만 담을 수 있어요. 고른 순서대로 맨 뒤에 담겨요.</p>
          <div className="mt-3">
            <SearchInput value={query} onChange={(e) => setQuery(e.target.value)} placeholder="장소 이름 · 지역 검색" aria-label="저장한 장소 검색" />
          </div>
          {candidates.length === 0 ? (
            <p className="py-8 text-center text-[13px] text-ink-sub">검색 결과가 없어요</p>
          ) : (
            <ul className="mt-2 max-h-[45dvh] divide-y divide-line overflow-y-auto">
              {candidates.map((s) => {
                const checked = selected.includes(s.place.id);
                return (
                  <li key={s.id}>
                    <PlaceListItem
                      place={s.place}
                      onClick={() => toggle(s.place.id)}
                      trailing={
                        <button
                          type="button"
                          onClick={() => toggle(s.place.id)}
                          aria-pressed={checked}
                          aria-label={`${s.place.name} ${checked ? "선택 취소" : "선택"}`}
                          className="flex size-11 shrink-0 items-center justify-center"
                        >
                          <CheckMark checked={checked} round />
                        </button>
                      }
                    />
                  </li>
                );
              })}
            </ul>
          )}
          {tooMany && (
            <Notice tone="danger" className="mt-3">한 번에 {MAX_PLACES_PER_ADD}곳까지 담을 수 있어요.</Notice>
          )}
          {add.isError && <Notice tone="danger" className="mt-3">{errorMessage(add.error)}</Notice>}
          <Button block className="mt-4" onClick={submit} loading={add.isPending} disabled={selected.length === 0 || tooMany}>
            {selected.length === 0 ? "담을 장소를 골라 주세요" : `${selected.length}곳 담기`}
          </Button>
        </>
      )}
    </div>
  );
}
