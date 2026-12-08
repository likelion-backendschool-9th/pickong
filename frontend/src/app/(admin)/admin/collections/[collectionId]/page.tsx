import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { isUuid } from "@/shared/lib/uuid";
import { CollectionDetailScreen } from "./CollectionDetailScreen";

export const metadata: Metadata = { title: "컬렉션 상세 | 관리자" };

export const instant = false;

export default async function Page({ params }: PageProps<"/admin/collections/[collectionId]">) {
  const { collectionId } = await params;
  if (!isUuid(collectionId)) notFound();
  return <CollectionDetailScreen collectionId={collectionId} />;
}
