"use client";

import Link from "next/link";
import { errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { Button } from "@/shared/ui/Button";
import { Chip } from "@/shared/ui/controls";
import { EmptyState, ErrorState, Skeleton } from "@/shared/ui/display";
import { SettlementPagination as Pagination } from "@/shared/ui/SettlementPagination";
import { adminRatingText, adminSalesText } from "@/entities/collection";
import { BackendPending } from "../_components/BackendPending";
import { ReportCard, ReportPage } from "../_components/Report";
import { isBackendMissing } from "../_lib/backendMissing";
import { oneOf, pageOf, pageParam } from "../_lib/urlParams";
import { useAdminSearch } from "../_lib/useAdminSearch";
import { useAdminCollections, type CollectionFilter } from "./_api/collectionsApi";
import { CollectionState, visibilityLabel, won } from "./_components/CollectionState";

const filters: Record<CollectionFilter, string> = {
  ALL: "전체", PAID: "유료", FREE: "무료", HIDDEN: "숨김", SALE_STOPPED: "판매 중지",
};
const values = Object.keys(filters) as CollectionFilter[];

export function CollectionsScreen() {
  const { params, setParam, setParams } = useAdminSearch();
  const filter = oneOf(params.get("filter"), values, "ALL");
  const query = params.get("q") ?? "";
  const page = pageOf(params.get("page"));
  const { data, isPending, isError, error, refetch } = useAdminCollections(filter, query, page);

  return (
    <ReportPage title="컬렉션 관리">
      <ReportCard title="컬렉션 목록">
        <div className="flex flex-wrap justify-between gap-3 border-b border-line px-5 py-3">
          <div className="flex flex-wrap gap-2" aria-label="컬렉션 필터">
            {values.map((value) => (
              <Chip key={value} selected={filter === value} onClick={() => setParams([
                { name: "filter", value, defaultValue: "ALL" }, { name: "page", value: "" },
              ])}>{filters[value]}</Chip>
            ))}
          </div>
          <form className="flex items-center gap-2" onSubmit={(event) => {
            event.preventDefault();
            const keyword = String(new FormData(event.currentTarget).get("q") ?? "").trim();
            setParams([{ name: "q", value: keyword }, { name: "page", value: "" }]);
          }}>
            <input key={query} type="search" name="q" defaultValue={query} maxLength={100}
              className="admin-input" aria-label="제목 또는 소유자" placeholder="제목 또는 소유자" />
            <Button type="submit" size="sm" variant="outline">검색</Button>
          </form>
        </div>
        {isPending ? <Skeleton className="m-5 h-48" />
          : isError ? (isBackendMissing(error) ? <BackendPending />
            : <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />)
            : (
              <>
                {data.items.length === 0 ? <EmptyState title="조건에 맞는 컬렉션이 없어요" /> : (
                  <div className="admin-scroll">
                    <table className="admin-table">
                      <thead>
                        <tr><th>제목</th><th>소유자</th><th>공개 범위</th><th>가격</th><th>상태</th><th>장소</th><th>구매</th><th>판매</th><th>별점</th></tr>
                      </thead>
                      <tbody>
                        {data.items.map((collection) => (
                          <tr key={collection.id}>
                            <td><Link href={routes.adminCollection(collection.id)} className="font-bold hover:underline">{collection.title}</Link></td>
                            <td>{collection.owner ?? "탈퇴한 사용자"}</td>
                            <td>{visibilityLabel[collection.visibility]}</td>
                            <td className="tabular-nums">{collection.price === null ? "무료" : won(collection.price)}</td>
                            <td><CollectionState collection={collection} /></td>
                            <td className="tabular-nums">{collection.placeCount.toLocaleString()}곳</td>
                            <td className="tabular-nums">{collection.purchaseCount.toLocaleString()}건</td>
                            <td className="tabular-nums">{adminSalesText(collection.price, collection.salesCount)}</td>
                            <td className="tabular-nums">{adminRatingText(collection.price, collection.ratingAverage, collection.ratingCount)}</td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                )}
                <Pagination page={page} hasNext={data.hasMore} label="컬렉션 페이지"
                  onChange={(next) => setParam("page", pageParam(next), "1")} />
              </>
            )}
      </ReportCard>
    </ReportPage>
  );
}
