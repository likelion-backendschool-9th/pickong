import type { ReactNode } from "react";
import { AdminSessionGate } from "./_lib/adminSession";

export default function AdminLayout({ children }: { children: ReactNode }) {
  return <AdminSessionGate>{children}</AdminSessionGate>;
}
