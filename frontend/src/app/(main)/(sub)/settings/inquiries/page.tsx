import type { Metadata } from "next";
import { InquiriesScreen } from "./InquiriesScreen";

export const metadata: Metadata = { title: "문의하기 | 찜콩" };

export default function Page() {
  return <InquiriesScreen />;
}
