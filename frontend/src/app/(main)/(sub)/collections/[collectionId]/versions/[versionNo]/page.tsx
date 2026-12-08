import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { VersionDetailScreen } from "./VersionDetailScreen";

export const metadata: Metadata = { title: "판매 버전" };

/** 버전 번호는 1 이상 정수의 표준 표기만 (백엔드와 같이 "01" · "+1"은 없는 번호) */
const VERSION_NO = /^[1-9]\d{0,8}$/;

export default async function CollectionVersionPage({ params }: PageProps<"/collections/[collectionId]/versions/[versionNo]">) {
  const { collectionId, versionNo } = await params;
  if (!VERSION_NO.test(versionNo)) notFound();
  return <VersionDetailScreen collectionId={collectionId} versionNo={versionNo} />;
}
