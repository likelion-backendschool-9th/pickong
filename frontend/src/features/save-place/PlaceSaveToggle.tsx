"use client";

import { MapPinCheck, MapPinPlus } from "lucide-react";
import { findSavedPlace, useDeleteSavedPlaces, useSavedPlaces, useSavePlaces } from "@/entities/place";
import { errorMessage } from "@/shared/api/errors";
import { Chip } from "@/shared/ui/controls";
import { useToast } from "@/shared/ui/Toast";

export function PlaceSaveToggle({ place, savedId }: {
  place: { id: string; name: string };
  savedId?: string | null;
}) {
  const toast = useToast();
  const savedPlaces = useSavedPlaces(savedId === undefined);
  const save = useSavePlaces();
  const remove = useDeleteSavedPlaces();
  const id = savedId === undefined ? findSavedPlace(savedPlaces.data, place.id)?.id : savedId;
  const pending = save.isPending || remove.isPending || (savedId === undefined && savedPlaces.isPending);
  const showError = (error: Error) => toast({ message: errorMessage(error) });

  return <Chip selected={!!id} disabled={pending} icon={id ? <MapPinCheck size={14} /> : <MapPinPlus size={14} />}
    onClick={() => {
      if (savedId === undefined && savedPlaces.isError) {
        showError(savedPlaces.error);
      } else if (id) {
        remove.mutate([id], { onError: showError });
      } else {
        save.mutate({ placeIds: [place.id], collectionIds: [], source: { type: "SEARCH", refId: null, label: "장소에서 저장" } },
          { onError: showError });
      }
    }}>
    {id ? "찜콩 취소" : "찜콩하기"}
  </Chip>;
}
