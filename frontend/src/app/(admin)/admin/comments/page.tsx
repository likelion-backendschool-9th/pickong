import type { Metadata } from "next";
import { CommentsScreen } from "./CommentsScreen";

export const metadata: Metadata = { title: "댓글 관리 · 관리자" };

export const instant = false;

export default function Page() {
  return <CommentsScreen />;
}
