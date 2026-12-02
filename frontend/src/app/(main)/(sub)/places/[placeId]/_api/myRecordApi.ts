import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { http } from "@/shared/api/http";

/* 저장한 장소에 남기는 나만의 기록: 태그 (나만 볼 수 있어요). 내 사진은 저장 장소 응답의 photo입니다 (#301, features/saved-place-photo) */

const tagsKey = (placeId: string) => ["me", "places", placeId, "tags"] as const;

export const usePlaceTags = (placeId: string) =>
  useQuery({ queryKey: tagsKey(placeId), queryFn: () => http.get<string[]>(`/me/places/${placeId}/tags`) });

export function useSavePlaceTags(placeId: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (tags: string[]) => http.put<string[]>(`/me/places/${placeId}/tags`, { tags }),
    onSuccess: (tags) => {
      qc.setQueryData(tagsKey(placeId), tags);
      qc.invalidateQueries({ queryKey: ["me", "tags"] });
    },
  });
}
