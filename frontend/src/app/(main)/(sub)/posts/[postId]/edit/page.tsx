import type { Metadata } from "next";
import { Suspense } from "react";
import { Skeleton } from "@/shared/ui/display";
import { EditPostScreen } from "./EditPostScreen";

export const metadata: Metadata = { title: "게시물 수정" };

/** 게시물 수정 (#327). 내 글만, 작성 화면을 원래 내용으로 채워 다시 씀 */
export default function EditPostPage({ params }: PageProps<"/posts/[postId]/edit">) {
  return (
    <Suspense fallback={<Skeleton className="h-dvh rounded-none" />}>
      {params.then(({ postId }) => (
        <EditPostScreen id={postId} />
      ))}
    </Suspense>
  );
}
