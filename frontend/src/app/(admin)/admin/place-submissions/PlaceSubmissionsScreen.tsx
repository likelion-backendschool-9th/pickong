"use client";

import { MapPinPlus } from "lucide-react";
import { useRouter, useSearchParams } from "next/navigation";
import { useMemo, useRef, useState } from "react";
import { ALL_CATEGORIES, categoryLabel, type PlaceCategory } from "@/entities/place";
import { usePlaceSubmissions } from "@/entities/place-submission";
import { errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { cn } from "@/shared/lib/cn";
import { formatClock, formatDotDate } from "@/shared/lib/date";
import { Button, ButtonLink } from "@/shared/ui/Button";
import { Chip, Tabs } from "@/shared/ui/controls";
import { EmptyState, ErrorState, Skeleton } from "@/shared/ui/display";
import { SearchInput } from "@/shared/ui/form";
import { TopBar } from "@/shared/ui/layout";
import { downloadCsv } from "../_lib/csv";
import { SubmissionStatusBadge } from "./_components/SubmissionStatusBadge";
import {
  countByStatus,
  filterSubmissions,
  parseSubmissionQuery,
  submissionSearchParams,
  type SubmissionQuery,
  type SubmissionStatusFilter,
} from "./_lib/filterSubmissions";

function formatWhen(iso: string) {
  return `${formatDotDate(iso)} ${formatClock(iso)}`;
}

const TABS: { value: SubmissionStatusFilter; label: string }[] = [
  { value: "ALL", label: "전체" },
  { value: "PENDING", label: "심사 대기" },
  { value: "APPROVED", label: "승인 완료" },
  { value: "REJECTED", label: "반려" },
];

export function PlaceSubmissionsScreen() {
  const router = useRouter();
  const searchParams = useSearchParams();
  const parsed = useMemo(() => parseSubmissionQuery(searchParams), [searchParams]);
  const [name, setName] = useState(parsed.name);
  const [submitter, setSubmitter] = useState(parsed.submitter);
  const timer = useRef<number | undefined>(undefined);
  const { data, isPending, isError, error, refetch } = usePlaceSubmissions();

  const replaceQuery = (patch: Partial<SubmissionQuery>, draft?: { name: string; submitter: string }) => {
    const params = new URLSearchParams(window.location.search);
    const qs = submissionSearchParams({ ...parseSubmissionQuery(params), name, submitter, ...draft, ...patch });
    if (qs === params.toString()) return;
    const path = routes.adminPlaceSubmissions();
    router.replace(qs ? `${path}?${qs}` : path, { scroll: false });
  };

  const scheduleText = (next: { name: string; submitter: string }) => {
    window.clearTimeout(timer.current);
    timer.current = window.setTimeout(() => replaceQuery({}, next), 300);
  };

  const counts = data ? countByStatus(data) : null;
  const filtered = data ? filterSubmissions(data, { ...parsed, name, submitter }) : [];
  const statValue = (value: number | undefined) => (isPending ? undefined : (value ?? null));

  return (
    <div>
      <TopBar title="제보 관리" backHref={routes.admin()} className="lg:px-5 lg:[&>button]:hidden" />
      <div className="px-6">
        <p className="text-[13px] leading-relaxed text-ink-sub">사용자가 직접 등록한 장소를 검토하고 승인 또는 반려할 수 있습니다.</p>
        <div className="mt-3 mb-4 grid grid-cols-2 gap-3 lg:grid-cols-4">
          <Stat label="전체 제보" value={statValue(counts?.all)} selected={parsed.status === "ALL"} onClick={() => replaceQuery({ status: "ALL" })} />
          <Stat label="심사 대기" value={statValue(counts?.pending)} selected={parsed.status === "PENDING"} onClick={() => replaceQuery({ status: "PENDING" })} />
          <Stat label="승인 완료" value={statValue(counts?.approved)} selected={parsed.status === "APPROVED"} onClick={() => replaceQuery({ status: "APPROVED" })} />
          <Stat label="반려" value={statValue(counts?.rejected)} selected={parsed.status === "REJECTED"} onClick={() => replaceQuery({ status: "REJECTED" })} />
        </div>
      </div>

      <div className="admin-panel">
      <div className="admin-tabs scrollbar-none overflow-x-auto">
        <Tabs items={TABS} value={parsed.status} onChange={(status) => replaceQuery({ status })} />
      </div>

      <div className="admin-toolbar">
        <SearchInput
          value={name}
          onChange={(e) => {
            const next = e.target.value;
            setName(next);
            scheduleText({ name: next, submitter });
          }}
          placeholder="장소명 검색"
          aria-label="장소명 검색"
        />
        <SearchInput
          value={submitter}
          onChange={(e) => {
            const next = e.target.value;
            setSubmitter(next);
            scheduleText({ name, submitter: next });
          }}
          placeholder="제보자 검색"
          aria-label="제보자 검색"
        />
        <div className="flex flex-wrap items-center gap-2">
          <label className="sr-only" htmlFor="submission-category">
            카테고리
          </label>
          <select
            id="submission-category"
            value={parsed.category}
            onChange={(e) => replaceQuery({ category: e.target.value === "ALL" ? "ALL" : (e.target.value as PlaceCategory) })}
            className="text-ink"
          >
            <option value="ALL">전체 카테고리</option>
            {ALL_CATEGORIES.map((category) => (
              <option key={category} value={category}>
                {categoryLabel(category)}
              </option>
            ))}
          </select>
          <div className="flex shrink-0 gap-1.5">
            <Chip selected={parsed.sort === "newest"} onClick={() => replaceQuery({ sort: "newest" })}>
              최신순
            </Chip>
            <Chip selected={parsed.sort === "oldest"} onClick={() => replaceQuery({ sort: "oldest" })}>
              오래된순
            </Chip>
          </div>
        </div>
        <Button size="sm" variant="outline" className="ml-auto" disabled={filtered.length === 0}
          onClick={() => downloadCsv("장소제보", ["번호", "장소명", "카테고리", "주소", "제보자", "접수 시각", "상태"],
            filtered.map((item) => [item.id, item.name, categoryLabel(item.category), item.address, item.submitter.nickname, formatWhen(item.submittedAt),
              item.status === "PENDING" ? "심사 대기" : item.status === "APPROVED" ? "승인 완료" : "반려"]))}>
          CSV 내려받기
        </Button>
      </div>

      {isPending ? (
        <Skeleton className="m-5 h-48" />
      ) : isError ? (
        <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />
      ) : filtered.length === 0 ? (
        <EmptyState
          icon={<MapPinPlus size={24} />}
          title={data.length === 0 ? "접수된 제보가 없어요" : "조건에 맞는 제보가 없어요"}
          description={data.length === 0 ? "사용자가 장소를 직접 등록하면 이곳에 표시됩니다." : "검색어나 필터를 바꿔 보세요."}
        />
      ) : (
        <div className="admin-scroll">
          <table className="admin-table">
            <thead>
              <tr>
                <th>번호</th>
                <th>장소명</th>
                <th>카테고리</th>
                <th>주소</th>
                <th>제보자</th>
                <th>접수 시각</th>
                <th>상태</th>
                <th className="text-right"></th>
              </tr>
            </thead>
            <tbody>
              {filtered.map((item) => (
                <tr key={item.id}>
                  <td className="text-ink-faint tabular-nums">{item.id}</td>
                  <td className="font-bold">{item.name}</td>
                  <td className="whitespace-nowrap">{categoryLabel(item.category)}</td>
                  <td className="text-ink-sub">{item.address || "주소 없음"}</td>
                  <td className="whitespace-nowrap">{item.submitter.nickname}</td>
                  <td className="whitespace-nowrap tabular-nums">{formatWhen(item.submittedAt)}</td>
                  <td><SubmissionStatusBadge status={item.status} /></td>
                  <td className="text-right">
                    <ButtonLink href={routes.adminPlaceSubmission(item.id)} size="sm" variant="outline">
                      상세보기
                    </ButtonLink>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      </div>
    </div>
  );
}

function Stat({ label, value, selected, onClick }: { label: string; value?: number | null; selected: boolean; onClick: () => void }) {
  return (
    <button
      type="button"
      onClick={onClick}
      aria-pressed={selected}
      className={cn("rounded-card border px-3 py-3 text-left", selected ? "border-primary-deep bg-soft" : "border-line bg-bg")}
    >
      <span className="block text-[12px] text-ink-sub">{label}</span>
      {value === undefined ? (
        <Skeleton className="mt-1 h-7 w-10" />
      ) : (
        <span className="mt-0.5 block text-[22px] font-bold tabular-nums">{value ?? "—"}</span>
      )}
    </button>
  );
}
