"use client";

import { useMutation, useQueryClient, type InfiniteData } from "@tanstack/react-query";
import { Ban } from "lucide-react";
import Link from "next/link";
import { requestBlockChange } from "@/features/block-user";
import { errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { formatRelative } from "@/shared/lib/date";
import { useLoadMore } from "@/shared/lib/useLoadMore";
import { Button } from "@/shared/ui/Button";
import { Avatar, EmptyState, ErrorState, Skeleton, Spinner } from "@/shared/ui/display";
import { TopBar } from "@/shared/ui/layout";
import { useToast } from "@/shared/ui/Toast";
import { blockKeys, useBlockedUsers } from "./_api/blocksApi";
import { withoutBlockedUser, type BlockedUser, type BlockedUserPage } from "./_lib/blockedList";

/**
 * 차단한 계정 목록 (#179). 최근 차단순 20명씩 무한 스크롤, 회원마다 [차단 해제]
 * 해제: 1. 요청(이미 해제됐으면 성공으로 봄) → 2. 목록에서 뺌 → 3. 다른 화면 캐시를 다시 불러옴
 */
export function BlockedUsersScreen() {
  const query = useBlockedUsers();
  const loadMoreRef = useLoadMore(query);
  const qc = useQueryClient();
  const toast = useToast();

  const unblock = useMutation({
    mutationFn: (user: BlockedUser) => requestBlockChange(user.username, false),
    onSuccess: (_data, user) => {
      // 목록을 다시 부르지 않고 바로 뺌 (다시 부르면 이미 내려 본 페이지까지 처음부터 불러옴)
      qc.setQueryData<InfiniteData<BlockedUserPage>>(blockKeys.list, (data) =>
        data ? { ...data, pages: withoutBlockedUser(data.pages, user.id) } : data,
      );
      toast({ message: `${user.username}님 차단을 해제했어요` });
      // 차단은 피드 · 댓글 · 프로필 · 검색에 다 걸려서 범위를 좁히지 않음. 이 목록은 위에서 고쳤으니 빼고 다시 불러옴
      qc.invalidateQueries({ predicate: (q) => !(q.queryKey[0] === "me" && q.queryKey[1] === "blocks") });
    },
    onError: (error) => toast({ message: errorMessage(error) }),
  });

  const users = query.data?.pages.flatMap((p) => p.users) ?? [];

  return (
    <div>
      <TopBar title="차단한 계정" backHref={routes.settings()} />
      <p className="px-5 pt-1 pb-3 text-[13px] text-ink-sub">
        차단한 계정과는 서로의 게시물 · 컬렉션 · 댓글이 보이지 않아요. 해제해도 끊긴 팔로우는 다시 생기지 않아요.
      </p>
      {query.isPending ? (
        <Skeleton className="mx-5 h-40" />
      ) : query.isError ? (
        <ErrorState message={errorMessage(query.error)} onRetry={() => query.refetch()} />
      ) : users.length === 0 ? (
        <EmptyState icon={<Ban size={24} />} title="차단한 계정이 없어요" description="프로필의 ⋯ 메뉴에서 계정을 차단할 수 있어요." />
      ) : (
        <ul className="px-5">
          {users.map((user) => {
            // 이 회원의 해제 요청이 처리 중인지 (다른 회원 버튼은 그대로 누를 수 있게)
            const pending = unblock.isPending && unblock.variables?.id === user.id;
            return (
              <li key={user.id} className="flex items-center gap-3 py-2.5">
                <Link href={routes.user(user.username)} className="flex min-w-0 flex-1 items-center gap-3">
                  <Avatar src={user.profileImageUrl} name={user.username} size={44} />
                  <div className="min-w-0">
                    <div className="truncate text-[14px] font-bold">{user.username}</div>
                    <div className="truncate text-[12px] text-ink-sub">{formatRelative(user.blockedAt)} 차단</div>
                  </div>
                </Link>
                <Button variant="outline" size="sm" loading={pending} disabled={pending} onClick={() => unblock.mutate(user)}>
                  차단 해제
                </Button>
              </li>
            );
          })}
        </ul>
      )}
      {/* 맨 아래가 보이면 다음 페이지를 부름 */}
      {query.hasNextPage && (
        <div ref={loadMoreRef} className="flex justify-center py-6">
          {query.isFetchingNextPage && <Spinner />}
        </div>
      )}
    </div>
  );
}
