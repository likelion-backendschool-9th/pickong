import type { Metadata } from "next";
import { AdminInquiriesScreen } from "./AdminInquiriesScreen";

export const metadata: Metadata = { title: "문의 처리 | 관리자" };

export default function Page() {
  return <AdminInquiriesScreen />;
}
