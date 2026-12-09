"use client";

import Link from "next/link";
import type { ReactNode } from "react";
import { ApiError, errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { visibilityLabel } from "@/shared/config/visibility";
import { formatDotDate } from "@/shared/lib/date";
import { Badge, EmptyState, ErrorState, Photo, Skeleton } from "@/shared/ui/display";
import { useAdminFeed } from "../../_api/adminApi";
import { ReportCard, ReportPage } from "../../_components/Report";

/** 관리자 게시물 상세 (#578). 회원 화면과 달리 비공개 · 팔로워 공개 · 숨긴 게시물도 그대로 보여 줌. 숨김 처리는 게시물 목록에서 함 */
export function FeedDetailScreen({ feedId }: { feedId: string }) {
  const { data, isPending, isError, error, refetch } = useAdminFeed(feedId);
  const back = <Link href={routes.adminContents()} className="text-sm font-bold text-primary-deep hover:underline">게시물 목록으로</Link>;

  if (isPending) return <ReportPage title="게시물 상세" aside={back}><Skeleton className="h-64" /></ReportPage>;
  if (isError) {
    return (
      <ReportPage title="게시물 상세" aside={back}>
        {error instanceof ApiError && error.code === "FEED_NOT_FOUND"
          ? <EmptyState title="게시물을 찾을 수 없어요" description="삭제된 게시물일 수 있어요." />
          : <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />}
      </ReportPage>
    );
  }

  const author = data.author;
  return (
    <ReportPage title="게시물 상세" description={author ? `@${author.username}의 게시물` : "탈퇴한 사용자의 게시물"} aside={back}>
      <div className="space-y-4">
        <ReportCard title="운영 상태">
          <dl className="grid grid-cols-2 gap-4 px-5 py-4 text-sm md:grid-cols-4">
            <Fact label="작성자">
              {author ? <Link href={routes.adminUser(author.id)} className="text-primary-deep hover:underline">@{author.username}</Link> : "탈퇴한 사용자"}
            </Fact>
            <Fact label="공개 범위">{visibilityLabel(data.visibility)}</Fact>
            <Fact label="숨김">{data.hidden ? <Badge tone="danger">숨김</Badge> : "표시 중"}</Fact>
            <Fact label="신고">{data.reportCount > 0 ? <Badge tone="danger">{data.reportCount}건</Badge> : "0건"}</Fact>
            <Fact label="좋아요 · 댓글">{`${data.likeCount.toLocaleString()} · ${data.commentCount.toLocaleString()}`}</Fact>
            <Fact label="작성일">{formatDotDate(data.createdAt)}</Fact>
            {data.updatedAt && data.updatedAt !== data.createdAt && <Fact label="수정일">{formatDotDate(data.updatedAt)}</Fact>}
            {data.sponsorName && <Fact label="광고">{data.sponsorName}</Fact>}
          </dl>
        </ReportCard>

        <ReportCard title="내용">
          <div className="space-y-4 px-5 py-4">
            {data.content && <p className="text-[14px] break-words whitespace-pre-wrap">{data.content}</p>}
            {data.items.length === 0 && !data.content && <p className="text-[13px] text-ink-faint">내용이 없는 게시물이에요</p>}
            {data.items.map((item, i) =>
              item.type === "PHOTO" ? (
                <figure key={i} className="max-w-md">
                  <div className="relative aspect-square overflow-hidden rounded-lg bg-fill">
                    {item.url && <Photo src={item.url} alt={`사진 ${i + 1}`} sizes="448px" />}
                  </div>
                  {(item.caption || item.placeName) && (
                    <figcaption className="mt-1.5 text-[13px] break-words whitespace-pre-wrap">
                      {item.caption}
                      {item.placeName && <span className="block text-[12px] text-ink-faint">{item.placeName}</span>}
                    </figcaption>
                  )}
                </figure>
              ) : (
                <div key={i} className="max-w-md rounded-lg border border-line px-4 py-3 text-[13px] break-words whitespace-pre-wrap">
                  {item.text}
                  {item.placeName && <span className="mt-1 block text-[12px] text-ink-faint">{item.placeName}</span>}
                </div>
              ),
            )}
          </div>
        </ReportCard>

        {data.places.length > 0 && (
          <ReportCard title="장소">
            <ul className="divide-y divide-line">
              {data.places.map((place) => (
                <li key={place.id} className="px-5 py-3 text-[13px]">
                  <p className="font-medium">{place.name}</p>
                  {place.address && <p className="text-ink-faint">{place.address}</p>}
                </li>
              ))}
            </ul>
          </ReportCard>
        )}
      </div>
    </ReportPage>
  );
}

function Fact({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div>
      <dt className="text-ink-sub">{label}</dt>
      <dd className="mt-1 font-medium">{children}</dd>
    </div>
  );
}
