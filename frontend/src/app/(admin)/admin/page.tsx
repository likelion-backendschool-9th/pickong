import type { Metadata } from "next";
import { AdminDashboard } from "./AdminDashboard";

export const metadata: Metadata = { title: "관리자" };

export const instant = false;

export default function AdminPage() {
  return <AdminDashboard />;
}
