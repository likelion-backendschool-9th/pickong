import type { Metadata } from "next";
import { connection } from "next/server";
import { PayoutAccountScreen } from "./PayoutAccountScreen";

export const metadata: Metadata = { title: "정산 계좌" };

export const instant = false;

export default async function PayoutAccountPage() {
  await connection();
  return <PayoutAccountScreen />;
}
