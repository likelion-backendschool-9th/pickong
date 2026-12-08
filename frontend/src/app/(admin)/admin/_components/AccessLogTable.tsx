"use client";

import { Button } from "@/shared/ui/Button";
import { Badge } from "@/shared/ui/display";
import type { AccessLog } from "../_api/accessApi";
import { browserLabel, eventLabel } from "../_lib/accessLabels";
import { auditTime } from "../_lib/auditLabels";
import { roleLabel } from "../_lib/permissions";

/** 접속 기록 표. 접속 기록 화면과 관리자 계정 상세가 같이 씀. onBlock을 주면 차단 안 된 IP에 '차단' 버튼 */
export function AccessLogTable({ items, showAdmin = true, onBlock }: {
  items: AccessLog[];
  showAdmin?: boolean;
  onBlock?: (ip: string) => void;
}) {
  return (
    <div className="admin-scroll">
      <table className="admin-table">
        <thead>
          <tr>
            <th>일시</th>
            <th>결과</th>
            {showAdmin && <th>관리자</th>}
            <th>IP</th>
            <th>브라우저</th>
          </tr>
        </thead>
        <tbody>
          {items.map((log) => (
            <tr key={log.id}>
              <td className="whitespace-nowrap tabular-nums">{auditTime(log.createdAt)}</td>
              <td className={log.event === "LOGIN_FAILURE" ? "text-danger" : undefined}>{eventLabel(log)}</td>
              {showAdmin && (
                <td>
                  <span className="block font-bold">{log.username}</span>
                  <span className="block text-ink-faint">{log.adminRole ? roleLabel(log.adminRole) : "없는 아이디"}</span>
                </td>
              )}
              <td className="whitespace-nowrap">
                <span className="tabular-nums">{log.ip}</span>
                {log.ipBlocked ? (
                  <Badge tone="danger" className="ml-2">차단 중</Badge>
                ) : onBlock && (
                  <Button size="sm" variant="ghost" className="ml-1" aria-label={`${log.ip} 차단`} onClick={() => onBlock(log.ip)}>차단</Button>
                )}
              </td>
              <td className="text-ink-sub" title={log.userAgent ?? undefined}>{browserLabel(log.userAgent)}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
