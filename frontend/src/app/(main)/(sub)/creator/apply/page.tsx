import type { Metadata } from "next";
import { connection } from "next/server";
import { mockOnlyApi } from "@/shared/config/mockOnlyApi.server";
import { CreatorApplyScreen } from "./CreatorApplyScreen";

export const metadata: Metadata = { title: "크리에이터 신청" };

export const instant = false;

export default async function CreatorApplyPage() {
  await connection();
  // 계좌 API는 아직 mock에만 있음. 실제 서버에서 요구하면 아무도 신청할 수 없게 됨
  return <CreatorApplyScreen requireAccount={mockOnlyApi()} />;
}
