import type { Metadata } from "next";
import { connection } from "next/server";
import { CreatorApplyScreen } from "./CreatorApplyScreen";

export const metadata: Metadata = { title: "크리에이터 신청" };

export const instant = false;

export default async function CreatorApplyPage() {
  await connection();
  return <CreatorApplyScreen requireAccount />;
}
