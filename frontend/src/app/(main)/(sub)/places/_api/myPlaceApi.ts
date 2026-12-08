import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { collectionKeys } from "@/entities/collection";
import { placeKeys, toPlace, type Place, type PlaceCategory, type PlaceDto } from "@/entities/place";
import { planKeys } from "@/entities/plan";
import { postKeys } from "@/entities/post";
import { http } from "@/shared/api/http";

/* 직접 등록한 장소 관리: 목록 · 수정 · 삭제 */

/** 내가 직접 등록한 장소. 개인 사진은 장소가 아니라 저장 장소의 photo입니다 (#301) */
export type MyPlace = Place;

/** 내 장소 수정. 공개 범위는 없습니다: 내 장소는 항상 나만 보고, 게시물에 올리면 그 게시물의 공개 범위를 따릅니다 (#312) */
export interface UpdatePlaceInput {
  name: string;
  category: PlaceCategory;
  description: string;
}

const myPlacesKey = ["me", "places"] as const;

export const useMyPlaces = () =>
  useQuery({
    queryKey: myPlacesKey,
    queryFn: async () => (await http.get<PlaceDto[]>("/me/places")).map(toPlace),
  });

export function useUpdatePlace(id: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (input: UpdatePlaceInput) => http.patch<PlaceDto>(`/places/${id}`, input).then(toPlace),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: myPlacesKey });
      qc.invalidateQueries({ queryKey: placeKeys.all });
    },
  });
}

/** 장소 삭제 (#508): 내 지도 · 컬렉션에서 빠지고, 게시물은 장소만 비워지며, 일정에서도 빠져서 그 화면들을 다시 불러옵니다 */
export function useDeletePlace() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (id: string) => http.delete<void>(`/places/${id}`),
    onSuccess: () => {
      for (const queryKey of [myPlacesKey, placeKeys.all, placeKeys.saved(), collectionKeys.all, postKeys.all, planKeys.all]) {
        qc.invalidateQueries({ queryKey });
      }
    },
  });
}
