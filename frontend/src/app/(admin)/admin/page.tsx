import type { Metadata } from "next";
import { connection } from "next/server";
import { mockOnlyApi } from "@/shared/config/mockOnlyApi.server";
import { AdminHome } from "./AdminHome";

export const metadata: Metadata = { title: "관리자" };

export const instant = false;

export default async function AdminPage() {
  await connection();
  return <AdminHome unifiedSummary={mockOnlyApi()} />;
}
