import type { ReactNode } from "react";
import { AdminShell } from "./_components/AdminShell";
import { AdminSessionGate } from "./_lib/adminSession";

export default function AdminLayout({ children }: { children: ReactNode }) {
  return (
    <div data-admin className="min-h-dvh">
      <AdminSessionGate>
        <AdminShell>{children}</AdminShell>
      </AdminSessionGate>
    </div>
  );
}
