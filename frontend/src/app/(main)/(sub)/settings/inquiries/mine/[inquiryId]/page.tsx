import type { Metadata } from "next";
import { InquiryDetailScreen } from "./InquiryDetailScreen";

export const metadata: Metadata = { title: "문의 상세 | 찜콩" };

export default async function Page({ params }: { params: Promise<{ inquiryId: string }> }) {
  const { inquiryId } = await params;
  return <InquiryDetailScreen inquiryId={inquiryId} />;
}
