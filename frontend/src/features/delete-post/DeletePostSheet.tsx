"use client";

import type { Post } from "@/entities/post";
import { errorMessage } from "@/shared/api/errors";
import { BottomSheet } from "@/shared/ui/BottomSheet";
import { Button } from "@/shared/ui/Button";
import { Notice } from "@/shared/ui/display";
import { useToast } from "@/shared/ui/Toast";
import { useDeletePost } from "./useDeletePost";

/**
 * 게시물 삭제 확인 (#327). 내 글 ⋯ 메뉴에서 엶
 * 하드 삭제라 댓글 · 좋아요도 같이 사라진다고 알리고, 지운 뒤에는 onDeleted로 부르는 쪽이 화면을 정리함(상세 화면이면 피드로)
 * 삭제 중에는 버튼이 로딩이라 두 번 눌리지 않고, 실패하면 시트 안에 오류를 보여 줘 다시 누를 수 있음
 */
export function DeletePostSheet({
  post,
  open,
  onClose,
  onDeleted,
}: {
  post: Post;
  open: boolean;
  onClose: () => void;
  onDeleted: () => void;
}) {
  const remove = useDeletePost(post);
  const toast = useToast();

  const confirm = async () => {
    try {
      const result = await remove.mutateAsync();
      toast({ message: result === "gone" ? "이미 삭제된 게시물이에요" : "게시물을 삭제했어요" });
      onClose();
      onDeleted();
    } catch {
      // 오류는 시트 안에 보여 줌 (remove.error)
    }
  };

  return (
    <BottomSheet
      open={open}
      onClose={() => {
        if (!remove.isPending) onClose();
      }}
      title="게시물을 삭제할까요?"
      description="삭제하면 되돌릴 수 없고, 댓글과 좋아요도 함께 사라져요."
      footer={
        <div className="flex flex-col gap-2">
          {remove.isError && <Notice tone="danger">{errorMessage(remove.error)}</Notice>}
          <div className="grid grid-cols-2 gap-2">
            <Button variant="outline" block onClick={onClose} disabled={remove.isPending}>
              취소
            </Button>
            <Button variant="danger" block onClick={confirm} loading={remove.isPending}>
              삭제
            </Button>
          </div>
        </div>
      }
    >
      {null}
    </BottomSheet>
  );
}
