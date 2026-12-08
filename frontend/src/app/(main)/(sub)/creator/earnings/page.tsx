import type { Metadata } from "next";
import { connection } from "next/server";
import { EarningsScreen } from "./EarningsScreen";

export const metadata: Metadata = { title: "수익 내역" };

export const instant = false;

export default async function EarningsPage() {
  await connection();
  return <EarningsScreen />;
}
