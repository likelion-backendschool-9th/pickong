import { useMutation, useQueryClient } from "@tanstack/react-query";
import { postApi, removePostFromCache, type Post } from "@/entities/post";
import { userKeys } from "@/entities/user";
import { ApiError } from "@/shared/api/errors";

/**
 * 게시물 삭제 (#327)
 * 1. DELETE /feeds/{id} → 2. 성공 · 이미 지워짐(404)이면 캐시에서 빼고 내 게시물 수를 다시 불러옴
 * 404는 다른 기기에서 이미 지운 경우라 실패로 보지 않음 (화면에 남아 있으면 안 되므로). 그 밖의 오류는 그대로 던짐
 *
 * @returns mutateAsync 결과: "deleted"(방금 지움) · "gone"(이미 없었음)
 */
export function useDeletePost(post: Post) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (): Promise<"deleted" | "gone"> => {
      try {
        await postApi.remove(post.id);
        return "deleted";
      } catch (error) {
        if (error instanceof ApiError && error.status === 404) return "gone";
        throw error;
      }
    },
    onSuccess: () => {
      removePostFromCache(qc, post.id);
      // 프로필의 게시물 수(나만 보기 글은 세지 않음)를 백엔드 값으로 다시 맞춤
      qc.invalidateQueries({ queryKey: userKeys.me() });
      qc.invalidateQueries({ queryKey: userKeys.detail(post.author.username) });
    },
  });
}
