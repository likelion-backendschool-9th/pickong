import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { isUuid } from "@/shared/lib/uuid";
import { FeedDetailScreen } from "./FeedDetailScreen";

export const metadata: Metadata = { title: "게시물 상세 | 관리자" };

export const instant = false;

/** 관리자 게시물 상세 (#578). 관리자는 공개 범위 · 숨김과 관계없이 게시물을 봄 */
export default async function Page({ params }: PageProps<"/admin/contents/[feedId]">) {
  const { feedId } = await params;
  if (!isUuid(feedId)) notFound();
  return <FeedDetailScreen feedId={feedId} />;
}
