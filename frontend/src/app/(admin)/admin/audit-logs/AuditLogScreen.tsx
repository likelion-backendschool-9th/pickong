"use client";

import { useRef, useState } from "react";
import { errorMessage } from "@/shared/api/errors";
import { Button } from "@/shared/ui/Button";
import { EmptyState, ErrorState, Skeleton } from "@/shared/ui/display";
import { useToast } from "@/shared/ui/Toast";
import { fetchAuditLogs, recordAuditLogExport, useAuditLogs, type AuditLog } from "../_api/operationsApi";
import { collectPages, downloadCsv } from "../_lib/csv";
import { createExportGate, exportAuditCsv } from "./exportAuditCsv";
import { dateOf, pageOf, pageParam } from "../_lib/urlParams";
import { useAdminSearch } from "../_lib/useAdminSearch";

const ACTIONS: Record<string, string> = {
  SANCTION_USER: "회원 제재",
  REVOKE_SANCTION: "제재 해제",
  HIDE_CONTENT: "콘텐츠 숨김",
  RESTORE_CONTENT: "콘텐츠 복원",
  DISMISS_REPORT: "신고 기각",
  APPROVE_CREATOR_APPLICATION: "크리에이터 승인",
  REJECT_CREATOR_APPLICATION: "크리에이터 반려",
  CREATE_PLACE: "장소 등록",
  UPDATE_PLACE: "장소 수정",
  DELETE_PLACE: "장소 삭제",
  ADMIN_AUDIT_LOG_CSV_EXPORT: "감사 기록 내보내기 요청",
};

const TARGETS: Record<string, string> = {
  USER: "회원",
  FEED: "게시물",
  COMMENT: "댓글",
  REPORT: "신고",
  PLACE: "장소",
  CREATOR_APPLICATION: "크리에이터 신청",
};

const ROLES = { SUPER_ADMIN: "최고 관리자", OPERATOR: "운영자", CS: "CS" };

const FIELD = "h-9 rounded-lg border border-line bg-bg px-3 text-[13px]";

/** 모르는 작업이나 대상은 저장된 값을 그대로 보여 줌 */
export function actionLabel(action: string) {
  return ACTIONS[action] ?? action;
}

export function targetLabel(log: Pick<AuditLog, "targetType" | "targetId" | "targetName">) {
  if (!log.targetType) return "-";
  return `${TARGETS[log.targetType] ?? log.targetType} ${log.targetName ?? `#${log.targetId}`}`;
}

export function AuditLogScreen() {
  const { params, setParam, setParams } = useAdminSearch();
  const filter = { action: params.get("action") ?? "", adminUsername: params.get("admin") ?? "", from: dateOf(params.get("from")), to: dateOf(params.get("to")) };
  const page = pageOf(params.get("page"));
  const setPage = (next: number) => setParam("page", pageParam(next), "1");
  const { data, isPending, isError, error, refetch } = useAuditLogs(filter, page);
  const change = (key: keyof typeof filter, value: string) => setParams([
    { name: key === "adminUsername" ? "admin" : key, value },
    { name: "page", value: "1", defaultValue: "1" },
  ]);
  const toast = useToast();
  const [exporting, setExporting] = useState(false);
  const gate = useRef(createExportGate());
  // 보고 있는 쪽이 아니라 조건에 맞는 기록 전체를 담은 뒤에만 다운로드를 기록함
  const exportAll = () => {
    void gate.current(async () => {
      setExporting(true);
      try {
        await exportAuditCsv({
          collect: () => collectPages((n) => fetchAuditLogs(filter, n)),
          record: (summary) => recordAuditLogExport(filter, summary),
          download: (items, truncated) => {
            downloadCsv("감사기록", ["번호", "일시", "관리자", "권한", "작업", "대상", "사유", "내용", "신고 번호"],
              items.map((log) => [log.id, new Date(log.createdAt).toLocaleString("ko-KR", { timeZone: "Asia/Seoul" }), log.adminUsername,
                ROLES[log.adminRole], actionLabel(log.actionType), targetLabel(log), log.reason, log.detail, log.sourceReportId]));
            void refetch();
            if (truncated) toast({ message: "일부만 담았어요. 기간을 좁혀 다시 받아 주세요." });
          },
        });
      } catch (e) {
        toast({ message: errorMessage(e) });
      } finally {
        setExporting(false);
      }
    });
  };

  return (
    <div className="mx-auto max-w-[1200px] px-8 py-8">
      <h1 className="text-[22px] leading-7 font-bold tracking-[-0.3px]">감사 기록</h1>
      <p className="mt-2 text-[13px] text-ink-sub">관리자가 처리한 작업 기록이에요. 최고 관리자만 볼 수 있고, 조회만 한 것은 남지 않아요.</p>

      <div className="mt-6 overflow-hidden rounded-lg border border-line bg-bg">
        <div className="flex flex-wrap items-center gap-2 border-b border-line px-5 py-3">
          <select className={FIELD} aria-label="작업 종류" value={filter.action} onChange={(e) => change("action", e.target.value)}>
            <option value="">모든 작업</option>
            {Object.entries(ACTIONS).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
          </select>
          <input className={FIELD} aria-label="관리자 아이디" placeholder="관리자 아이디 (정확히)" value={filter.adminUsername} onChange={(e) => change("adminUsername", e.target.value)} />
          <input className={FIELD} type="date" aria-label="시작일" value={filter.from} onChange={(e) => change("from", e.target.value)} />
          <span className="text-ink-faint">~</span>
          <input className={FIELD} type="date" aria-label="종료일" value={filter.to} onChange={(e) => change("to", e.target.value)} />
          <Button size="sm" variant="outline" className="ml-auto" disabled={exporting || !data?.items.length} onClick={exportAll}>
            {exporting ? "모으는 중" : "CSV 내려받기"}
          </Button>
        </div>

        {isPending ? (
          <Skeleton className="m-5 h-48" />
        ) : isError ? (
          <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />
        ) : data.items.length === 0 ? (
          <EmptyState title="조건에 맞는 기록이 없어요" />
        ) : (
          <div className="admin-scroll">
            <table className="admin-table">
              <thead>
                <tr>
                  <th>일시</th>
                  <th>관리자</th>
                  <th>작업</th>
                  <th>대상</th>
                  <th>사유 · 내용</th>
                </tr>
              </thead>
              <tbody>
                {data.items.map((log) => (
                  <tr key={log.id}>
                    <td className="whitespace-nowrap tabular-nums">{new Date(log.createdAt).toLocaleString("ko-KR", { timeZone: "Asia/Seoul" })}</td>
                    <td>
                      <span className="block font-bold">{log.adminUsername}</span>
                      <span className="block text-ink-faint">{ROLES[log.adminRole]}</span>
                    </td>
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
          <Button size="sm" variant="outline" disabled={page === 0} onClick={() => setPage(page - 1)}>이전</Button>
          <Button size="sm" variant="outline" disabled={!data?.hasNext} onClick={() => setPage(page + 1)}>다음</Button>
        </div>
      </div>
    </div>
  );
}
