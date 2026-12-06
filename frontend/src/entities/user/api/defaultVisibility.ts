import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { http } from "@/shared/api/http";
import type { Visibility } from "@/shared/config/visibility";

/**
 * 새 게시물 · 새 컬렉션의 기본 공개 범위 (#482, common '설정'). 설정 화면이 고르고, 게시물 작성 · 컬렉션 만들기 ·
 * 장소 저장 중 바로 만드는 컬렉션이 처음 값으로 씁니다. 응답이 그대로 도메인 모양이라 따로 변환하지 않습니다.
 */
export interface DefaultVisibility {
  post: Visibility;
  collection: Visibility;
}

/** 불러오기 전이나 실패했을 때 쓰는 값. 서버의 저장 전 기본값(이 설정 전의 화면 동작)과 같습니다 */
export const FALLBACK_DEFAULT_VISIBILITY: DefaultVisibility = { post: "PUBLIC", collection: "PRIVATE" };

const key = ["me", "default-visibility"] as const;

export const useDefaultVisibility = () =>
  useQuery({
    queryKey: key,
    queryFn: () => http.get<DefaultVisibility>("/me/default-visibility"),
    staleTime: 5 * 60_000,
  });

export function useSaveDefaultVisibility() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (value: DefaultVisibility) => http.put<DefaultVisibility>("/me/default-visibility", value),
    onSuccess: (saved) => qc.setQueryData(key, saved),
  });
}
