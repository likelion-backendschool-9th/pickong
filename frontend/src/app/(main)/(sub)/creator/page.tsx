import type { Metadata } from "next";
import { connection } from "next/server";
import { mockOnlyApi } from "@/shared/config/mockOnlyApi.server";
import { CreatorScreen } from "./CreatorScreen";

export const metadata: Metadata = { title: "크리에이터" };

export const instant = false;

export default async function CreatorPage() {
  await connection();
  return <CreatorScreen mockExtras={mockOnlyApi()} />;
}
