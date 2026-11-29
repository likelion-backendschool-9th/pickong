"use client";

import { createContext, useContext, type ReactNode } from "react";
import { useAdminSession } from "../../_lib/adminSession";

type AdminPlaceAccess = { kind: "mock" } | { kind: "admin"; role: string; sessionKey: string } | null;
const Access = createContext<AdminPlaceAccess>(null);

export function AdminPlaceAccessProvider({ access, children }: { access: AdminPlaceAccess; children?: ReactNode }) {
  return <Access.Provider value={access}>{children}</Access.Provider>;
}

export function AdminPlaceSessionAccess({ children }: { children: ReactNode }) {
  return <AdminPlaceAccessProvider access={useAdminSession()}>{children}</AdminPlaceAccessProvider>;
}

export function adminPlaceWriteSubject(access: AdminPlaceAccess): string | null {
  if (access?.kind === "mock") return "mock";
  if (access?.kind === "admin" && access.sessionKey && ["SUPER_ADMIN", "OPERATOR"].includes(access.role)) {
    return `admin:${access.sessionKey}`;
  }
  return null;
}

export function useAdminPlaceWriteSubject() {
  return adminPlaceWriteSubject(useContext(Access));
}
