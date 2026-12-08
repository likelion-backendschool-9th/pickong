"use client";

import { Map } from "lucide-react";
import { useRouter, useSearchParams } from "next/navigation";
import { useEffect, useMemo, useRef, useState } from "react";
import { ALL_CATEGORIES, categoryLabel, type PlaceCategory } from "@/entities/place";
import { routes } from "@/shared/config/routes";
import { Button, ButtonLink } from "@/shared/ui/Button";
import { EmptyState, ErrorState, Skeleton } from "@/shared/ui/display";
import { SearchInput } from "@/shared/ui/form";
import { TopBar } from "@/shared/ui/layout";
import { downloadCsv } from "../../_lib/csv";
import { useAdminPlaces } from "../_api/queries";
import {
  adminPlaceSearchParams,
  filterAdminPlaces,
  hasAdminPlaceFilter,
  paginateAdminPlaces,
  parseAdminPlaceQuery,
  type AdminPlaceListQuery,
  type AdminPlaceSourceFilter,
} from "../_lib/filterAdminPlaces";
import { SettlementPagination as Pagination } from "@/shared/ui/SettlementPagination";
import { AdminPlaceRow } from "./AdminPlaceCard";
import { adminPlaceAccessError } from "../_lib/saveError";
import { useAdminPlaceWriteSubject } from "../_lib/writeAccess";

/** 지도 관리 목록의 뒤로가기는 방문 기록과 관계없이 관리자 메인으로 갑니다. */
export function leaveAdminPlaces(push: (path: string) => void) {
  push(routes.admin());
}

const SOURCE_OPTIONS: { value: AdminPlaceSourceFilter; label: string }[] = [
  { value: "ALL", label: "전체 출처" },
  { value: "SYSTEM", label: "시스템" },
  { value: "CUSTOM", label: "사용자 등록" },
  { value: "AI_EXTRACTED", label: "AI 추출" },
  { value: "OTHER", label: "기타 출처" },
];

export function AdminPlacesScreen() {
  const router = useRouter();
  const searchParams = useSearchParams();
  const parsed = useMemo(() => parseAdminPlaceQuery(searchParams), [searchParams]);
  const [name, setName] = useState(parsed.q);
  const written = useRef(parsed.q);
  const timer = useRef<number | undefined>(undefined);
  const { data, isPending, isError, error, refetch } = useAdminPlaces();
  const canWrite = !!useAdminPlaceWriteSubject();

  useEffect(() => {
    if (parsed.q === written.current) return;
    written.current = parsed.q;
    setName(parsed.q);
  }, [parsed.q]);

  const replaceQuery = (patch: Partial<AdminPlaceListQuery>, draftName = name) => {
    const params = new URLSearchParams(window.location.search);
    // 검색어나 필터가 바뀌면 첫 쪽으로, 쪽만 바꾸는 경우는 patch 의 page 를 씀
    const next = { ...parseAdminPlaceQuery(params), q: draftName, page: 0, ...patch };
    const qs = adminPlaceSearchParams(next);
    if (qs === params.toString()) return;
    written.current = next.q.trim();
    const path = routes.adminPlaces();
    router.replace(qs ? `${path}?${qs}` : path, { scroll: false });
  };

  const scheduleName = (next: string) => {
    window.clearTimeout(timer.current);
    timer.current = window.setTimeout(() => replaceQuery({}, next), 300);
  };

  const reset = () => {
    window.clearTimeout(timer.current);
    setName("");
    written.current = "";
    replaceQuery({ q: "", category: "ALL", source: "ALL", page: 0 }, "");
  };

  const query = { ...parsed, q: name };
  const filtered = data ? filterAdminPlaces(data, query) : [];
  const paged = paginateAdminPlaces(filtered, parsed.page);
  const filtering = hasAdminPlaceFilter(query);

  // 범위를 벗어난 page 는 화면이 마지막 쪽으로 보정하므로 주소도 같은 값으로 맞춤. 데이터가 오기 전과 검색어 입력 중에는 건드리지 않음
  useEffect(() => {
    if (!data || name !== parsed.q || parsed.page === paged.page) return;
    const qs = adminPlaceSearchParams({ ...parsed, page: paged.page });
    router.replace(qs ? `${routes.adminPlaces()}?${qs}` : routes.adminPlaces(), { scroll: false });
  }, [data, name, parsed, paged.page, router]);
  const listQuery = adminPlaceSearchParams(parsed);
  const [deletingId, setDeletingId] = useState<string | null>(null);

  return (
    <div>
      <TopBar title="지도 관리" onBack={() => leaveAdminPlaces(router.push)} className="lg:px-5 lg:[&>button]:hidden" />
      <div className="flex items-start justify-between gap-3 px-5 pt-1">
        <p className="min-w-0 text-[13px] leading-relaxed text-ink-sub">공개 지도에 제공되는 장소를 조회하고 관리할 수 있어요.</p>
        {canWrite && <ButtonLink href={routes.adminNewPlace()} size="md" className="shrink-0">
          장소 추가
        </ButtonLink>}
      </div>

      <div className="admin-panel">
      <div className="admin-toolbar">
        <SearchInput
          value={name}
          onChange={(event) => {
            const next = event.target.value;
            setName(next);
            scheduleName(next);
          }}
          placeholder="이름 또는 주소 검색"
          aria-label="장소 이름 또는 주소 검색"
        />
        <div className="contents">
          <label className="sr-only" htmlFor="admin-place-category">
            카테고리
          </label>
          <select
            id="admin-place-category"
            value={parsed.category}
            onChange={(event) => replaceQuery({ category: event.target.value === "ALL" ? "ALL" : (event.target.value as PlaceCategory) })}
            className="text-ink"
          >
            <option value="ALL">전체 카테고리</option>
            {ALL_CATEGORIES.map((category) => (
              <option key={category} value={category}>
                {categoryLabel(category)}
              </option>
            ))}
          </select>
          <label className="sr-only" htmlFor="admin-place-source">
            출처
          </label>
          <select
            id="admin-place-source"
            value={parsed.source}
            onChange={(event) => replaceQuery({ source: event.target.value as AdminPlaceSourceFilter })}
            className="text-ink"
          >
            {SOURCE_OPTIONS.map((option) => (
              <option key={option.value} value={option.value}>
                {option.label}
              </option>
            ))}
          </select>
        </div>
        <div className="ml-auto flex items-center gap-3">
          {data ? (
            <p className="text-[12px] text-ink-sub tabular-nums">{filtering ? `검색 결과 ${filtered.length}곳` : `전체 ${data.length}곳`}</p>
          ) : (
            <Skeleton className="h-4 w-16" />
          )}
          {filtering && (
            <button type="button" onClick={reset} className="h-9 rounded-control px-2 text-[13px] font-medium text-primary-deep">
              초기화
            </button>
          )}
          <Button size="md" variant="outline" disabled={filtered.length === 0}
            onClick={() => downloadCsv("장소", ["장소명", "주소", "카테고리", "출처"],
              filtered.map((place) => [place.name, place.address, place.category,
                SOURCE_OPTIONS.find((option) => option.value === place.sourceType)?.label ?? place.sourceType]))}>
            CSV 내려받기
          </Button>
        </div>
      </div>

      {isPending ? (
        <Skeleton className="m-5 h-48" />
      ) : isError && !data ? (
        <ErrorState message={adminPlaceAccessError(error) ?? "장소 목록을 불러오지 못했어요."} onRetry={() => refetch()} />
      ) : data && data.length === 0 ? (
        <EmptyState icon={<Map size={24} />} title="등록된 장소가 없어요." description="관리자가 장소를 등록하면 이곳에 표시됩니다." />
      ) : filtered.length === 0 ? (
        <EmptyState icon={<Map size={24} />} title="검색 조건에 맞는 장소가 없어요." description="검색어나 필터를 바꿔 보세요.">
          <Button variant="outline" size="md" onClick={reset}>
            검색 조건 초기화
          </Button>
        </EmptyState>
      ) : (
        <>
          {isError && data && (
            <div className="mx-5 mt-4 flex items-center justify-between gap-3 rounded-card bg-soft px-4 py-3">
              <p className="text-[13px] text-ink-sub">최신 목록을 불러오지 못했어요.</p>
              <button type="button" onClick={() => refetch()} className="h-9 shrink-0 rounded-control border border-line px-3 text-[13px] font-medium">
                다시 시도
              </button>
            </div>
          )}
          <div className="admin-scroll">
            <table className="admin-table">
              <thead>
                <tr>
                  <th>장소</th>
                  <th>주소</th>
                  <th>카테고리</th>
                  <th>출처</th>
                  <th>권한</th>
                  <th className="text-right">작업</th>
                </tr>
              </thead>
              <tbody>
                {paged.items.map((place) => (
                  <AdminPlaceRow key={place.id} place={place} listQuery={listQuery} blocked={deletingId != null && deletingId !== place.id} onPending={setDeletingId} />
                ))}
              </tbody>
            </table>
          </div>
          <Pagination page={paged.page} hasNext={paged.hasNext} label="장소 페이지" onChange={(next) => replaceQuery({ page: next })} />
        </>
      )}
      </div>
    </div>
  );
}
