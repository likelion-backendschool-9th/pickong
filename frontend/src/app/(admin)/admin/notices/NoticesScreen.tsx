"use client";

import Link from "next/link";
import { errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { cn } from "@/shared/lib/cn";
import { Badge, ErrorState, Skeleton } from "@/shared/ui/display";
import { BackendPending } from "../_components/BackendPending";
import { isBackendMissing } from "../_lib/backendMissing";
import { ReportCard, ReportPage } from "../_components/Report";
import { useTermsOverview, type TermsVersion } from "./_api/termsApi";
import { TERMS_SLUG, TYPE_LABEL, daysUntil, formatRate, typeSummary, verifyTerms, type VersionState } from "./_lib/terms";

const date = (at: string) => new Date(at).toLocaleDateString("ko-KR", { timeZone: "Asia/Seoul", year: "numeric", month: "2-digit", day: "2-digit" }).replace(/\.\s*/g, ".").replace(/\.$/, "");

const STATE: Record<VersionState, { label: string; tone: "lime" | "neutral" | "danger" }> = {
  CURRENT: { label: "시행 중", tone: "lime" },
  UPCOMING: { label: "시행 예정", tone: "neutral" },
  PAST: { label: "이전 버전", tone: "neutral" },
};

const LATER = ["공지 작성과 게시", "중요 공지 고정과 노출 기간", "회원 앱의 공지 목록과 알림"];

function Bar({ value }: { value: number | null }) {
  return (
    <div className="h-1.5 rounded-full bg-fill" role="img" aria-label={`동의율 ${formatRate(value)}`}>
      <div className="h-full rounded-full bg-admin-gauge" style={{ width: `${value ?? 0}%` }} />
    </div>
  );
}

function Versions({ versions, states, now }: { versions: TermsVersion[]; states: VersionState[]; now: string }) {
  return (
    <div className="admin-scroll">
      <table className="admin-table">
        <thead>
          <tr>
            <th>버전</th>
            <th>시행일</th>
            <th>상태</th>
            <th>재동의</th>
            <th className="text-right">동의한 회원</th>
          </tr>
        </thead>
        <tbody>
          {[...versions].reverse().map((v, k) => {
            const state = states[versions.length - 1 - k];
            return (
              <tr key={v.version}>
                <td className="font-medium tabular-nums">v{v.version}</td>
                <td className="tabular-nums">{date(v.effectiveAt)}</td>
                <td>
                  <Badge tone={STATE[state].tone}>{STATE[state].label}</Badge>
                  {state === "UPCOMING" && <span className="ml-2 text-[12px] text-ink-faint">{daysUntil(v.effectiveAt, now) === 0 ? "오늘" : `${daysUntil(v.effectiveAt, now)}일 뒤`}</span>}
                </td>
                <td>{v.requiresReconsent ? "다시 받음" : "받지 않음"}</td>
                <td className="text-right tabular-nums">{v.agreed.toLocaleString()}명</td>
              </tr>
            );
          })}
        </tbody>
      </table>
    </div>
  );
}

export function NoticesScreen() {
  const { data, isPending, isError, error, refetch } = useTermsOverview();
  const failures = data ? verifyTerms(data) : [];

  return (
    <ReportPage title="약관 · 공지">
      <p className="-mt-3 text-[13px] text-ink-sub">
        약관 문구는 회원의 동의 이력을 남기려고 새 버전을 DB에 넣어서 바꿔요. 여기서는 어느 버전이 시행 중이고 회원이 얼마나 동의했는지 봐요.
      </p>
      {isPending ? (
        <Skeleton className="h-96" />
      ) : isError ? (
        isBackendMissing(error) ? <BackendPending /> : <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />
      ) : (
        <>
          {failures.length > 0 && (
            <p role="alert" className="rounded-lg border border-danger/30 bg-danger-soft px-4 py-2.5 text-[13px] text-danger">
              서버 숫자가 서로 맞지 않아요: {failures.join(", ")}. 개발팀에 알려 주세요.
            </p>
          )}
          <div className="grid gap-4 lg:grid-cols-3">
            {data.types.map((entry) => {
              const { type } = entry;
              const s = typeSummary(entry, data.members, data.generatedAt);
              const required = s.current?.required ?? false;
              const warn = required && s.notAgreed != null && s.notAgreed > 0;
              return (
                <section key={type} className="min-w-0 rounded-lg border border-line bg-bg px-5 py-4">
                  <div className="flex items-center justify-between gap-2">
                    <h2 className="truncate text-[14px] font-bold">{TYPE_LABEL[type]}</h2>
                    <Badge tone={required ? "lime" : "neutral"}>{required ? "필수" : "선택"}</Badge>
                  </div>
                  <p className="mt-3 flex items-baseline gap-2">
                    <span className="text-[28px] leading-9 font-bold tracking-[-0.8px] tabular-nums">{s.current ? `v${s.current.version}` : "-"}</span>
                    <span className="text-[12px] text-ink-faint">{s.current ? `${date(s.current.effectiveAt)}부터` : "시행 중인 버전 없음"}</span>
                  </p>
                  {s.agreed == null ? (
                    <p className="mt-4 text-[13px] text-ink-sub">유효한 동의 수를 받지 못해 집계할 수 없어요.</p>
                  ) : (
                    <div className="mt-4 space-y-1.5">
                      <p className="flex justify-between text-[13px]">
                        <span className="text-ink-sub">유효한 동의</span>
                        <span className="tabular-nums"><b>{formatRate(s.agreeRate)}</b> <span className="text-ink-faint">{s.agreed.toLocaleString()}명</span></span>
                      </p>
                      <Bar value={s.agreeRate} />
                      <p className={cn("text-[12px]", warn ? "font-medium text-danger" : "text-ink-faint")}>
                        {required ? `동의하지 않은 회원 ${s.notAgreed?.toLocaleString()}명${warn ? ", 필수 약관이에요" : ""}` : `수신하지 않는 회원 ${s.notAgreed?.toLocaleString()}명, 선택 약관이라 동의하지 않아도 이용해요`}
                      </p>
                    </div>
                  )}
                  {s.upcoming && (
                    <p className="mt-3 rounded-md bg-fill px-3 py-2 text-[12px] text-ink-sub">
                      v{s.upcoming.version}이 {date(s.upcoming.effectiveAt)}에 시행돼요 ({daysUntil(s.upcoming.effectiveAt, data.generatedAt)}일 뒤){s.upcoming.requiresReconsent ? ". 기존 회원에게 다시 동의를 받아요." : ""}
                    </p>
                  )}
                  <Link href={routes.terms(TERMS_SLUG[type])} target="_blank" className="mt-3 inline-block text-[13px] font-medium text-primary-deep hover:underline">약관 전문 보기</Link>
                </section>
              );
            })}
          </div>
          <p className="text-[12px] text-ink-faint">가입 회원 {data.members.toLocaleString()}명 기준이에요. 유효한 동의는 재동의가 필요한 버전 이후에 동의한 경우만 세고, 탈퇴한 회원과 철회한 동의는 빼요.</p>

          {data.types.map((entry) => (
            <ReportCard key={entry.type} title={`${TYPE_LABEL[entry.type]} 버전 이력`}>
              <Versions versions={entry.versions} states={typeSummary(entry, data.members, data.generatedAt).states} now={data.generatedAt} />
            </ReportCard>
          ))}

          <ReportCard title="공지" note="준비 중">
            <p className="px-5 pt-4 text-[13px] text-ink-sub">공지는 서비스에 기능이 아직 없어서, 회원에게 보여 줄 곳(공지 목록과 알림)이 먼저 필요해요. 그 뒤에 아래 기능을 만들어요.</p>
            <ul className="px-5 py-3">
              {LATER.map((item) => <li key={item} className="border-t border-line py-2.5 text-[13px] first:border-0">{item}</li>)}
            </ul>
          </ReportCard>
        </>
      )}
    </ReportPage>
  );
}
