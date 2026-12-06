import type { ReactNode } from "react";
import { AdminPlaceSessionAccess } from "./_lib/writeAccess";

export default function Layout({ children }: { children: ReactNode }) {
  return <AdminPlaceSessionAccess>{children}</AdminPlaceSessionAccess>;
}
