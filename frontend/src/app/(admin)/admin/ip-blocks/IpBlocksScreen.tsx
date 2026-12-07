"use client";

import { useState } from "react";
import { errorMessage } from "@/shared/api/errors";
import { Button } from "@/shared/ui/Button";
import { Chip } from "@/shared/ui/controls";
import { Badge, EmptyState, ErrorState, Skeleton } from "@/shared/ui/display";
import { useToast } from "@/shared/ui/Toast";
import { useIpBlocks, useReleaseIpBlock, type IpBlock } from "../_api/accessApi";
import { BlockIpSheet } from "../_components/BlockIpSheet";
import { ReasonSheet } from "../_components/ReasonSheet";
import { auditTime } from "../_lib/auditLabels";
import { useAdminSession } from "../_lib/adminSession";
import { roleLabel } from "../_lib/permissions";
import { oneOf, pageOf, pageParam } from "../_lib/urlParams";
import { useAdminSearch } from "../_lib/useAdminSearch";

const TABS = ["ACTIVE", "ENDED"] as const;

/** 관리자 화면 IP 차단 목록 (#502). 탭 · 쪽은 URL에 둠 */
export function IpBlocksScreen() {
  const role = useAdminSession()?.role;
  const { params, setParams } = useAdminSearch();
  const status = oneOf(params.get("status"), TABS, "ACTIVE");
  const page = pageOf(params.get("page"));
  const { data, isPending, isError, error, refetch, isPlaceholderData } = useIpBlocks(status, page);
  const release = useReleaseIpBlock();
  const toast = useToast();
  const [blocking, setBlocking] = useState(false);
  const [releasing, setReleasing] = useState<IpBlock | null>(null);
  const go = (next: { status?: string; page?: number }) => setParams([
    { name: "status", value: next.status ?? status, defaultValue: "ACTIVE" },
    { name: "page", value: pageParam(next.page ?? 0), defaultValue: "1" },
  ]);

  return (
    <div className="mx-auto max-w-[1200px] px-8 py-8">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h1 className="text-[22px] leading-7 font-bold tracking-[-0.3px]">IP 차단</h1>
          <p className="mt-2 text-[13px] text-ink-sub">
            차단된 IP는 관리자 로그인과 관리자 화면을 쓸 수 없어요. 회원 서비스는 막지 않아요.
            {role === "OPERATOR" && " 최고 관리자가 막은 IP는 최고 관리자만 풀 수 있어요."}
          </p>
        </div>
        <Button variant="danger" onClick={() => setBlocking(true)}>IP 차단</Button>
      </div>

      <div className="mt-6 overflow-hidden rounded-lg border border-line bg-bg">
        <div className="flex gap-2 border-b border-line px-5 py-3">
          <Chip selected={status === "ACTIVE"} onClick={() => go({ status: "ACTIVE" })}>차단 중</Chip>
          <Chip selected={status === "ENDED"} onClick={() => go({ status: "ENDED" })}>끝난 차단</Chip>
        </div>
        {isPending ? (
          <Skeleton className="m-5 h-40" />
        ) : isError ? (
          <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />
        ) : data.length === 0 ? (
          <EmptyState title={status === "ACTIVE" ? "차단 중인 IP가 없어요" : "끝난 차단이 없어요"} />
        ) : (
          <div className="admin-scroll">
            <table className="admin-table">
              <thead>
                <tr>
                  <th>IP</th>
                  <th>사유</th>
                  <th>차단한 사람</th>
                  <th>차단 시각</th>
                  <th>{status === "ACTIVE" ? "풀리는 시각" : "끝난 시각"}</th>
                  {status === "ACTIVE" && <th className="text-right">작업</th>}
                </tr>
              </thead>
              <tbody>
                {data.map((block) => (
                  <tr key={block.id}>
                    <td className="font-bold whitespace-nowrap tabular-nums">{block.ip}</td>
                    <td className="max-w-80 break-words">{block.reason}</td>
                    <td>
                      <span className="block">{block.blockedBy}</span>
                      <span className="block text-ink-faint">{roleLabel(block.blockedByRole)}</span>
                    </td>
                    <td className="whitespace-nowrap tabular-nums">{auditTime(block.createdAt)}</td>
                    <td className="whitespace-nowrap tabular-nums">
                      {status === "ACTIVE" ? (block.expiresAt ? auditTime(block.expiresAt) : <Badge tone="danger">무기한</Badge>) : (
                        <>
                          {auditTime(block.releasedAt ?? block.expiresAt ?? block.createdAt)}
                          <span className="block text-ink-faint">
                            {block.releasedBy ? `${block.releasedBy} 해제${block.releaseReason ? ` · ${block.releaseReason}` : ""}` : "기간 끝남"}
                          </span>
                        </>
                      )}
                    </td>
                    {status === "ACTIVE" && (
                      <td className="text-right">
                        {block.releasable
                          ? <Button size="sm" variant="outline" onClick={() => { release.reset(); setReleasing(block); }}>해제</Button>
                          : <span className="text-[12px] text-ink-faint">최고 관리자만</span>}
                      </td>
                    )}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
        <div className="flex items-center justify-end gap-3 border-t border-line px-5 py-3 text-[13px]">
          <span className="text-ink-faint tabular-nums">{page + 1}쪽</span>
          <Button size="sm" variant="outline" disabled={page === 0} onClick={() => go({ page: page - 1 })}>이전</Button>
          <Button size="sm" variant="outline" disabled={isPlaceholderData || (data?.length ?? 0) < 50} onClick={() => go({ page: page + 1 })}>다음</Button>
        </div>
      </div>

      {blocking && <BlockIpSheet onClose={() => setBlocking(false)} />}
      <ReasonSheet open={!!releasing} title={`${releasing?.ip ?? ""} 차단 해제`} placeholder="해제 사유 (선택)" required={false}
        description="해제하면 이 IP에서 바로 관리자 화면을 다시 쓸 수 있어요." confirmLabel="해제" loading={release.isPending}
        error={release.isError ? release.error : null} onClose={() => setReleasing(null)}
        onConfirm={(reason) => releasing && release.mutate({ id: releasing.id, reason }, {
          onSuccess: () => { toast({ message: `${releasing.ip} 차단을 풀었어요` }); setReleasing(null); },
        })} />
    </div>
  );
}
