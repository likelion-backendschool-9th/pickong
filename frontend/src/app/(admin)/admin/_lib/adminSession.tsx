"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { createContext, useContext, useRef, useState, type FormEvent, type ReactNode } from "react";
import { ApiError, errorMessage } from "@/shared/api/errors";
import { http } from "@/shared/api/http";
import { ErrorState, Skeleton } from "@/shared/ui/display";
import type { AdminRole } from "./permissions";

/** id · username은 관리자 계정 화면에서 본인을 구분하는 데 씀 (#502) */
type Session = { id: string; username: string; role: AdminRole; sessionKey: string };
const SessionContext = createContext<Session | null>(null);
const sessionKey = ["adminSession"] as const;

export const useAdminSession = () => useContext(SessionContext);

async function currentAdmin(): Promise<Session | null> {
  try {
    return await http.get<Session>("/admin/auth/me");
  } catch (error) {
    if (error instanceof ApiError && (error.status === 401 || error.status === 403)) return null;
    throw error;
  }
}

export function useAdminLogout() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: () => http.post<void>("/admin/auth/logout"),
    onSuccess: async () => {
      await client.cancelQueries({ queryKey: sessionKey });
      client.setQueryData(sessionKey, null);
      client.removeQueries({ queryKey: ["admin"] });
    },
  });
}

export function AdminSessionGate({ children }: { children?: ReactNode }) {
  const client = useQueryClient();
  const session = useQuery({ queryKey: sessionKey, queryFn: currentAdmin, retry: false, staleTime: 0 });
  const [pending, setPending] = useState(false);
  const [failure, setFailure] = useState<string | null>(null);
  const submitting = useRef(false);

  if (session.isPending) return <Skeleton className="h-52" />;
  if (session.isError) return <ErrorState message={errorMessage(session.error)} onRetry={() => void session.refetch()} />;
  if (session.data) {
    return <SessionContext.Provider value={session.data}>{children}</SessionContext.Provider>;
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (submitting.current) return;
    const values = new FormData(event.currentTarget);
    const password = event.currentTarget.elements.namedItem("password") as HTMLInputElement;
    password.value = "";
    submitting.current = true;
    setPending(true);
    setFailure(null);
    try {
      await http.get<void>("/admin/auth/csrf");
      const admin = await http.post<Session>("/admin/auth/login", {
        username: String(values.get("username") ?? ""), password: String(values.get("password") ?? ""),
      });
      await client.cancelQueries({ queryKey: sessionKey });
      client.removeQueries({ queryKey: ["admin"] });
      client.setQueryData(sessionKey, admin);
    } catch (error) {
      setFailure(error instanceof ApiError && error.status === 401 ? "아이디 또는 비밀번호를 확인해 주세요." : errorMessage(error));
    } finally {
      submitting.current = false;
      setPending(false);
    }
  }

  return (
    <div className="flex min-h-dvh items-center justify-center bg-admin-backdrop px-5">
    <form className="w-full max-w-sm space-y-4 rounded-card border border-line bg-bg p-7" onSubmit={submit}>
      <h1 className="text-lg font-bold">찜콩 관리자 로그인</h1>
      <label className="block text-sm">관리자 아이디
        <input name="username" autoComplete="username" required maxLength={50} className="mt-1 block w-full rounded-control border border-line px-3 py-2" />
      </label>
      <label className="block text-sm">비밀번호
        <input name="password" type="password" autoComplete="current-password" required maxLength={72} className="mt-1 block w-full rounded-control border border-line px-3 py-2" />
      </label>
      {failure && <p role="alert" className="text-sm text-danger">{failure}</p>}
      <button type="submit" disabled={pending} className="h-10 w-full rounded-control bg-primary text-sm font-bold text-on-primary">로그인</button>
    </form>
    </div>
  );
}
