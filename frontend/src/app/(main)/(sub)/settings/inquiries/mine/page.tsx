import type { Metadata } from "next";
import { Suspense } from "react";
import { MyInquiriesScreen } from "./MyInquiriesScreen";

export const metadata: Metadata = { title: "내 문의 | 찜콩" };

export default function Page() {
  return <Suspense fallback={<p className="p-5">문의 내역을 불러오는 중이에요.</p>}><MyInquiriesScreen /></Suspense>;
}
