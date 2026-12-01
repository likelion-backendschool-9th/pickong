import type { Metadata } from "next";
import { mockOnlyApi } from "@/shared/config/mockOnlyApi";
import { CreatorScreen } from "./CreatorScreen";

export const metadata: Metadata = { title: "크리에이터" };

export default function CreatorPage() {
  return <CreatorScreen mockExtras={mockOnlyApi()} />;
}
