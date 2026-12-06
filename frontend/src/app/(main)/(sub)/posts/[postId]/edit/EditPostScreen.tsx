"use client";

import { useEffect, useRef } from "react";
import { usePost } from "@/entities/post";
import { useMe } from "@/entities/user";
import { errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { ErrorState, Skeleton } from "@/shared/ui/display";
import { Screen, TopBar } from "@/shared/ui/layout";
import { ComposeFlow } from "../../_components/ComposeFlow";
import { fromPost } from "../../_lib/draft";

/**
 * 게시물 수정 화면 (#327)
 * 1. 게시물 · 내 정보 불러오기 → 2. 내 글이 아니면 막음(화면에서만, 백엔드도 403) → 3. 사진 id가 없으면 막음 → 4. 작성 화면을 수정 모드로
 * 사진 id(mediaFileId)는 작성자 본인이 볼 때만 오므로, 없으면 원래 사진을 다시 보낼 수 없어 수정할 수 없음
 */
export function EditPostScreen({ id }: { id: string }) {
  const post = usePost(id);
  const me = useMe();
  // 사진 id가 없는 응답(사진 id를 주기 전의 오래된 캐시 등)이면 한 번만 다시 불러와 봄 (#330 리뷰)
  const editable = !!post.data && !!fromPost(post.data);
  const refetched = useRef(false);
  useEffect(() => {
    if (post.data && !editable && !refetched.current) {
      refetched.current = true;
      void post.refetch();
    }
  }, [post, editable]);

  if (post.isPending || me.isPending || (!editable && post.isFetching)) return <Skeleton className="h-dvh rounded-none" />;

  const blocked = (message: string) => (
    <Screen>
      <TopBar title="게시물 수정" backHref={routes.post(id)} />
      <ErrorState message={message} />
    </Screen>
  );

  if (post.isError) return blocked(errorMessage(post.error));
  if (!me.data || me.data.id !== post.data.author.id) return blocked("내가 쓴 게시물만 수정할 수 있어요.");
  if (!editable) return blocked("사진 정보를 불러오지 못해 수정할 수 없어요. 잠시 후 다시 시도해 주세요.");
  return <ComposeFlow editing={post.data} />;
}
