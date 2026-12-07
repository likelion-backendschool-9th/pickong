import type { Metadata } from "next";
import { Suspense } from "react";
import { CommentsScreen } from "./CommentsScreen";

export const metadata: Metadata = { title: "댓글 관리 · 관리자" };

export const instant = false;

export default function Page() {
  return <Suspense fallback={<p className="p-5">댓글을 불러오는 중이에요.</p>}><CommentsScreen /></Suspense>;
}
