import type { ReactNode } from "react";
import { AdminSessionGate } from "./_lib/adminSession";

export default function AdminLayout({ children }: { children: ReactNode }) {
  const port = process.env.MOCK_PORT ?? "4000";
  const localMock = `http://localhost:${port}`;
  const apiBase = (process.env.API_BASE_URL ?? localMock).replace(/\/+$/, "");
  const mock = !process.env.BACKEND_URL && [localMock, `http://127.0.0.1:${port}`].includes(apiBase);
  return <AdminSessionGate mock={mock}>{children}</AdminSessionGate>;
}
