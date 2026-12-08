"use client";

import { ChevronLeft } from "lucide-react";
import Link from "next/link";
import { useState, type ReactNode } from "react";
import { ApiError, errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { BottomSheet } from "@/shared/ui/BottomSheet";
import { Button } from "@/shared/ui/Button";
import { Badge, EmptyState, ErrorState, Notice, Skeleton } from "@/shared/ui/display";
import { Field, Input } from "@/shared/ui/form";
import { useToast } from "@/shared/ui/Toast";
import { useAccessLogs } from "../../_api/accessApi";
import { AccessLogTable } from "../../_components/AccessLogTable";
import { BlockIpSheet } from "../../_components/BlockIpSheet";
import { ConfirmSheet } from "../../_components/ConfirmSheet";
import { ReasonSheet } from "../../_components/ReasonSheet";
import { actionLabel, auditTime, targetLabel } from "../../_lib/auditLabels";
import { useAdminSession } from "../../_lib/adminSession";
import { can, ROLE_LABEL, type AdminRole } from "../../_lib/permissions";
import { pageOf, pageParam } from "../../_lib/urlParams";
import { useAdminSearch } from "../../_lib/useAdminSearch";
import {
  useAdminAccount, useAdminAccountActions, useChangeAdminRole, useDeleteAdminAccount, useResetAdminPassword,
  useRestoreAdminAccount, useSuspendAdminAccount, type AdminAccount,
} from "../_api/accountsApi";
import { dateTime, passwordError, STATUS_LABEL } from "../_lib/accountForm";

type Sheet = "suspend" | "restore" | "delete" | "role" | "password" | null;

/** 관리자 · 스태프 계정 상세: 정보, 관리 버튼, 그 사람이 한 작업 (#502) */
export function AccountDetailScreen({ adminId }: { adminId: string }) {
  const { data: account, isPending, isError, error, refetch } = useAdminAccount(adminId);
  if (isPending) return <Skeleton className="m-8 h-64" />;
  if (isError) {
    if (error instanceof ApiError && error.status === 404) {
      return <EmptyState title="관리자 계정을 찾을 수 없어요" description="없거나 볼 수 없는 계정이에요." />;
    }
    return <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />;
  }
  return (
    <div className="mx-auto max-w-[1200px] px-8 py-8">
      <Link href={routes.adminAccounts()} className="inline-flex items-center gap-1 text-[13px] text-ink-sub hover:text-ink">
        <ChevronLeft size={15} /> 관리자 계정
      </Link>
      <Summary account={account} />
      <Actions account={account} />
      <LoginHistory account={account} />
    </div>
  );
}

function Summary({ account }: { account: AdminAccount }) {
  const [sheet, setSheet] = useState<Sheet>(null);
  const status = STATUS_LABEL[account.status];
  return (
    <section className="mt-4 rounded-lg border border-line bg-bg p-6">
      <div className="flex flex-wrap items-center gap-2">
        <h1 className="text-[22px] leading-7 font-bold tracking-[-0.3px]">{account.username}</h1>
        <Badge tone="neutral">{ROLE_LABEL[account.role] ?? account.role}</Badge>
        <Badge tone={status.tone}>{status.label}</Badge>
        {account.self && <Badge tone="neutral">나</Badge>}
      </div>
      {account.statusReason && (
        <Notice tone={account.status === "DELETED" ? "info" : "warning"} className="mt-3">
          {status.label} 사유: {account.statusReason} ({dateTime(account.statusChangedAt)})
        </Notice>
      )}
      <dl className="mt-4 grid gap-x-8 gap-y-3 text-[13px] sm:grid-cols-2 lg:grid-cols-3">
        <Item label="만든 사람">{account.createdBy ?? "-"}</Item>
        <Item label="만든 날">{dateTime(account.createdAt)}</Item>
        <Item label="마지막 로그인">{dateTime(account.lastLoginAt)}</Item>
        <Item label="작업 수">{account.actionCount.toLocaleString()}건</Item>
        <Item label="마지막 작업">{dateTime(account.lastActionAt)}</Item>
      </dl>
      {account.manageable && (
        <div className="mt-5 flex flex-wrap gap-2 border-t border-line pt-4">
          {account.status === "ACTIVE" && <Button size="sm" variant="outline" onClick={() => setSheet("suspend")}>정지</Button>}
          {account.status === "DISABLED" && <Button size="sm" variant="outline" onClick={() => setSheet("restore")}>정지 해제</Button>}
          {account.roleChangeable && <Button size="sm" variant="outline" onClick={() => setSheet("role")}>역할 변경</Button>}
          <Button size="sm" variant="outline" onClick={() => setSheet("password")}>비밀번호 초기화</Button>
          <Button size="sm" variant="danger" className="ml-auto" onClick={() => setSheet("delete")}>계정 삭제</Button>
        </div>
      )}
      {!account.manageable && !account.self && account.status !== "DELETED" && (
        <p className="mt-4 text-[12px] text-ink-faint">같은 등급 이상의 계정은 관리할 수 없어요.</p>
      )}
      <AccountSheets account={account} sheet={sheet} onClose={() => setSheet(null)} />
    </section>
  );
}

function Item({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div>
      <dt className="text-ink-sub">{label}</dt>
      <dd className="mt-0.5 font-bold tabular-nums">{children}</dd>
    </div>
  );
}

function AccountSheets({ account, sheet, onClose }: { account: AdminAccount; sheet: Sheet; onClose: () => void }) {
  const toast = useToast();
  const suspend = useSuspendAdminAccount();
  const restore = useRestoreAdminAccount();
  const remove = useDeleteAdminAccount();
  const changeRole = useChangeAdminRole();
  const nextRole: AdminRole = account.role === "OPERATOR" ? "STAFF" : "OPERATOR";
  const done = (message: string) => () => { toast({ message }); onClose(); };
  const close = () => { suspend.reset(); restore.reset(); remove.reset(); changeRole.reset(); onClose(); };
  return (
    <>
      <ReasonSheet open={sheet === "suspend"} title={`${account.username} 정지`} placeholder="정지 사유 (필수)"
        description="정지하면 바로 로그아웃되고 다시 로그인할 수 없어요. 해제할 때까지 계속돼요."
        confirmLabel="정지" danger loading={suspend.isPending} error={suspend.isError ? suspend.error : null} onClose={close}
        onConfirm={(reason) => suspend.mutate({ id: account.id, reason }, { onSuccess: done(`${account.username} 계정을 정지했어요`) })} />
      <ReasonSheet open={sheet === "delete"} title={`${account.username} 삭제`} placeholder="삭제 사유 (필수)"
        description="삭제하면 되돌릴 수 없고, 이 아이디도 다시 쓸 수 없어요. 이 사람이 한 작업 기록은 남아요."
        confirmLabel="삭제" danger loading={remove.isPending} error={remove.isError ? remove.error : null} onClose={close}
        onConfirm={(reason) => remove.mutate({ id: account.id, reason }, { onSuccess: done(`${account.username} 계정을 삭제했어요`) })} />
      {sheet === "restore" && (
        <ConfirmSheet title="정지 해제" rows={[["계정", account.username], ["정지 사유", account.statusReason ?? "-"]]}
          note="해제하면 바로 다시 로그인할 수 있어요." confirmLabel="해제" loading={restore.isPending}
          error={restore.isError ? restore.error : null} onClose={close}
          onConfirm={() => restore.mutate(account.id, { onSuccess: done(`${account.username} 계정의 정지를 해제했어요`) })} />
      )}
      {sheet === "role" && (
        <ConfirmSheet title="역할 변경" rows={[["계정", account.username], ["지금", ROLE_LABEL[account.role]], ["바꿀 역할", ROLE_LABEL[nextRole]]]}
          note="다음 요청부터 바로 바뀐 권한이 적용돼요." confirmLabel="바꾸기" loading={changeRole.isPending}
          error={changeRole.isError ? changeRole.error : null} onClose={close}
          onConfirm={() => changeRole.mutate({ id: account.id, role: nextRole }, { onSuccess: done(`${account.username}의 역할을 ${ROLE_LABEL[nextRole]}(으)로 바꿨어요`) })} />
      )}
      {sheet === "password" && <PasswordSheet account={account} onClose={close} />}
    </>
  );
}

function PasswordSheet({ account, onClose }: { account: AdminAccount; onClose: () => void }) {
  const reset = useResetAdminPassword();
  const toast = useToast();
  const [password, setPassword] = useState("");
  const [touched, setTouched] = useState(false);
  const validation = passwordError(password);
  const submit = () => {
    setTouched(true);
    if (validation || reset.isPending) return;
    reset.mutate({ id: account.id, password }, { onSuccess: () => { toast({ message: "비밀번호를 바꿨어요" }); onClose(); } });
  };
  return (
    <BottomSheet open onClose={onClose} dismissible={!reset.isPending} title={`${account.username} 비밀번호 초기화`}
      footer={
        <div className="grid grid-cols-2 gap-2">
          <Button variant="outline" block disabled={reset.isPending} onClick={onClose}>취소</Button>
          <Button block loading={reset.isPending} disabled={touched && !!validation} onClick={submit}>바꾸기</Button>
        </div>
      }
    >
      <Field label="새 비밀번호" htmlFor="admin-new-password" hint="8자 이상, 영문과 숫자를 함께. 계정 주인에게 따로 전해 주세요." error={touched && validation}>
        <Input id="admin-new-password" type="password" autoComplete="new-password" disabled={reset.isPending} value={password}
          onChange={(e) => setPassword(e.target.value)} />
      </Field>
      {reset.isError && <Notice tone="danger" className="mt-3">{errorMessage(reset.error)}</Notice>}
    </BottomSheet>
  );
}

/** 이 사람이 한 작업. 최신순 50건씩, 쪽은 주소에 둠 */
function Actions({ account }: { account: AdminAccount }) {
  const { params, setParam } = useAdminSearch();
  const page = pageOf(params.get("page"));
  const { data, isPending, isError, error, refetch } = useAdminAccountActions(account.id, page);
  return (
    <section className="mt-6 overflow-hidden rounded-lg border border-line bg-bg">
      <h2 className="border-b border-line px-5 py-3 text-[14px] font-bold">한 작업 <span className="font-normal text-ink-faint">{account.actionCount.toLocaleString()}건</span></h2>
      {isPending ? (
        <Skeleton className="m-5 h-40" />
      ) : isError ? (
        <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />
      ) : data.items.length === 0 ? (
        <EmptyState title="아직 한 작업이 없어요" description="제재 · 숨김 · 심사 같은 처리가 여기에 남아요. 조회만 한 것은 남지 않아요." />
      ) : (
        <div className="admin-scroll">
          <table className="admin-table">
            <thead>
              <tr>
                <th>일시</th>
                <th>작업</th>
                <th>대상</th>
                <th>사유 · 내용</th>
              </tr>
            </thead>
            <tbody>
              {data.items.map((log) => (
                <tr key={log.id}>
                  <td className="whitespace-nowrap tabular-nums">{auditTime(log.createdAt)}</td>
                  <td className="whitespace-nowrap">{actionLabel(log.actionType)}</td>
                  <td>
                    {targetLabel(log)}
                    {log.sourceReportId !== null && <span className="block text-ink-faint">신고 #{log.sourceReportId}에서 처리</span>}
                  </td>
                  <td className="max-w-md break-all">
                    {log.reason && <p>{log.reason}</p>}
                    {log.detail && <p className="text-[12px] text-ink-faint">{log.detail}</p>}
                    {!log.reason && !log.detail && "-"}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      <div className="flex items-center justify-end gap-3 border-t border-line px-5 py-3 text-[13px]">
        <span className="text-ink-faint tabular-nums">{page + 1}쪽</span>
        <Button size="sm" variant="outline" disabled={page === 0} onClick={() => setParam("page", pageParam(page - 1), "1")}>이전</Button>
        <Button size="sm" variant="outline" disabled={!data?.hasNext} onClick={() => setParam("page", pageParam(page + 1), "1")}>다음</Button>
      </div>
    </section>
  );
}

/** 이 사람의 로그인 · 실패 · 로그아웃 기록. 쪽은 URL accessPage (#502) */
function LoginHistory({ account }: { account: AdminAccount }) {
  const role = useAdminSession()?.role;
  const { params, setParam } = useAdminSearch();
  const page = pageOf(params.get("accessPage"));
  const { data, isPending, isError, error, refetch } = useAccessLogs({ adminId: account.id }, page);
  const [blocking, setBlocking] = useState<string | null>(null);
  return (
    <section className="mt-6 overflow-hidden rounded-lg border border-line bg-bg">
      <h2 className="border-b border-line px-5 py-3 text-[14px] font-bold">접속 기록</h2>
      {isPending ? (
        <Skeleton className="m-5 h-32" />
      ) : isError ? (
        <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />
      ) : data.items.length === 0 ? (
        <EmptyState title="아직 접속 기록이 없어요" />
      ) : (
        <AccessLogTable items={data.items} showAdmin={false} onBlock={can(role, "MANAGE_IP_BLOCKS") && !account.self ? setBlocking : undefined} />
      )}
      <div className="flex items-center justify-end gap-3 border-t border-line px-5 py-3 text-[13px]">
        <span className="text-ink-faint tabular-nums">{page + 1}쪽</span>
        <Button size="sm" variant="outline" disabled={page === 0} onClick={() => setParam("accessPage", pageParam(page - 1), "1")}>이전</Button>
        <Button size="sm" variant="outline" disabled={!data?.hasNext} onClick={() => setParam("accessPage", pageParam(page + 1), "1")}>다음</Button>
      </div>
      {blocking && <BlockIpSheet initialIp={blocking} onClose={() => setBlocking(null)} />}
    </section>
  );
}
