import { useQuery } from "@tanstack/react-query";
import { collectionApi, type Collection } from "@/entities/collection";
import { postApi, type Post } from "@/entities/post";
import { userApi, type User } from "@/entities/user";
import type { SearchTab } from "../_lib/searchQuery";

type Result =
  | { type: "user"; items: User[] }
  | { type: "post"; items: Post[] }
  | { type: "collection"; items: Collection[] };

/**
 * 통합 검색(`GET /search?q=&type=`, common 5.20). 대상마다 각 엔티티의 search를 부릅니다.
 * 응답 항목이 대상별 목록 응답과 같은 모양이라, 결과마다 상세를 다시 부르지 않습니다(#372).
 */
async function search(q: string, type: SearchTab, signal: AbortSignal): Promise<Result> {
  switch (type) {
    case "user":
      return { type, items: await userApi.search(q, signal) };
    case "post":
      return { type, items: await postApi.search(q, signal) };
    case "collection":
      return { type, items: await collectionApi.search(q, signal) };
  }
}

export const useSearch = (q: string, type: SearchTab) =>
  useQuery({
    queryKey: ["search", type, q],
    queryFn: ({ signal }) => search(q, type, signal),
    enabled: q.trim().length > 0,
  });
