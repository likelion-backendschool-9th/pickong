import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { http } from "@/shared/api/http";
import type { DefaultVisibility } from "../model";
import { userKeys } from "./queries";

/* 기본 공개 범위 (#482, common '설정'). 응답이 그대로 도메인 모양(model의 DefaultVisibility)이라 따로 변환하지 않습니다. */

/** 불러오기 전이나 실패했을 때 쓰는 값. 서버의 저장 전 기본값(이 설정 전의 화면 동작)과 같습니다 */
export const FALLBACK_DEFAULT_VISIBILITY: DefaultVisibility = { post: "PUBLIC", collection: "PRIVATE" };

export const useDefaultVisibility = () =>
  useQuery({
    queryKey: userKeys.defaultVisibility(),
    queryFn: () => http.get<DefaultVisibility>("/me/default-visibility"),
    staleTime: 5 * 60_000,
  });

export function useSaveDefaultVisibility() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (value: DefaultVisibility) => http.put<DefaultVisibility>("/me/default-visibility", value),
    onSuccess: (saved) => qc.setQueryData(userKeys.defaultVisibility(), saved),
  });
}
