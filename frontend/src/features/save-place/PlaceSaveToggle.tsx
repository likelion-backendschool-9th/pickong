"use client";

import { MapPinCheck, MapPinPlus } from "lucide-react";
import { useState } from "react";
import { findSavedPlace, useDeleteSavedPlaces, useSavedPlaces, useSavePlaces } from "@/entities/place";
import { errorMessage } from "@/shared/api/errors";
import { Chip } from "@/shared/ui/controls";
import { useToast } from "@/shared/ui/Toast";
import { CollectionAddSheet } from "./CollectionAddSheet";

/**
 * 찜콩 · 찜콩 취소 칩. 찜콩하면 내 지도에 바로 저장하고, 이어서 컬렉션에도 담을지 묻습니다 (#548).
 * 저장 뒤 이 칩이 화면에서 사라지는 곳(지도 카드: 찜콩한 장소는 공개 핀에서 빠짐)은 onSaved를 주고 시트를 직접 엽니다.
 */
export function PlaceSaveToggle({ place, savedId, onSaved }: {
  place: { id: string; name: string };
  savedId?: string | null;
  /** 주면 저장 뒤 이 칩의 컬렉션 시트 대신 이 함수를 부릅니다 */
  onSaved?: () => void;
}) {
  const toast = useToast();
  const savedPlaces = useSavedPlaces(savedId === undefined);
  const save = useSavePlaces();
  const remove = useDeleteSavedPlaces();
  const id = savedId === undefined ? findSavedPlace(savedPlaces.data, place.id)?.id : savedId;
  const pending = save.isPending || remove.isPending || (savedId === undefined && savedPlaces.isPending);
  const showError = (error: Error) => toast({ message: errorMessage(error) });
  const [collectionOpen, setCollectionOpen] = useState(false);

  return <>
  <Chip selected={!!id} disabled={pending} icon={id ? <MapPinCheck size={14} /> : <MapPinPlus size={14} />}
    onClick={() => {
      if (savedId === undefined && savedPlaces.isError) {
        showError(savedPlaces.error);
      } else if (id) {
        remove.mutate([id], { onError: showError });
      } else {
        save.mutate({ placeIds: [place.id], collectionIds: [], source: { type: "SEARCH", refId: null, label: "장소에서 저장" } },
          { onSuccess: () => (onSaved ? onSaved() : setCollectionOpen(true)), onError: showError });
      }
    }}>
    {id ? "찜콩 취소" : "찜콩하기"}
  </Chip>
  <CollectionAddSheet open={collectionOpen} onClose={() => setCollectionOpen(false)} place={place} title="내 지도에 저장했어요" />
  </>;
}
