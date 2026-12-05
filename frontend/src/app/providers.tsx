"use client";

import { QueryClientProvider } from "@tanstack/react-query";
import { useState, type ReactNode } from "react";
import { makeQueryClient } from "@/shared/api/queryClient";
import { ToastProvider } from "@/shared/ui/Toast";
import { VisitBeacon } from "./VisitBeacon";

export function Providers({ children }: { children: ReactNode }) {
  const [client] = useState(makeQueryClient);
  return (
    <QueryClientProvider client={client}>
      <ToastProvider>{children}</ToastProvider>
      <VisitBeacon />
    </QueryClientProvider>
  );
}
