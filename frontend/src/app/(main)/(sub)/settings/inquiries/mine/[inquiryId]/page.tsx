import type { Metadata } from "next";
import { Suspense } from "react";
import { InquiryDetailScreen } from "./InquiryDetailScreen";

export const metadata: Metadata = { title: "문의 상세 | 찜콩" };

export default function Page({ params }: { params: Promise<{ inquiryId: string }> }) {
  return <Suspense fallback={<p className="p-5">문의 내용을 불러오는 중이에요.</p>}><InquiryDetail params={params} /></Suspense>;
}

async function InquiryDetail({ params }: { params: Promise<{ inquiryId: string }> }) {
  const { inquiryId } = await params;
  return <InquiryDetailScreen inquiryId={inquiryId} />;
}
