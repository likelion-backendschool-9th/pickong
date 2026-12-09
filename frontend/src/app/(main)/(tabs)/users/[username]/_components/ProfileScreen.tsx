"use client";

import { ChevronDown, List, Map as MapIcon, Menu, Plus } from "lucide-react";
import Link from "next/link";
import { usePathname, useRouter, useSearchParams } from "next/navigation";
import { useEffect, useState, type RefCallback } from "react";
import { CollectionCard, useUserCollections } from "@/entities/collection";
import { useStartConversation } from "@/entities/conversation";
import { PostGrid, PostPlaceRow, useBookmarkedPosts, useUserPosts } from "@/entities/post";
import { useUser, type User } from "@/entities/user";
import { UnblockButton } from "@/features/block-user";
import { FollowButton } from "@/features/follow-user";
import { CollectionOrderEditor } from "@/features/reorder-collections";
import { errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { cn } from "@/shared/lib/cn";
import { Button, ButtonLink } from "@/shared/ui/Button";
import { Chip, Tabs } from "@/shared/ui/controls";
import { Avatar, Badge, EmptyState, ErrorState, Skeleton } from "@/shared/ui/display";
import { PageHeader, TopBar } from "@/shared/ui/layout";
import { SideSheet } from "@/shared/ui/SideSheet";
import { useToast } from "@/shared/ui/Toast";
import { useLoadMore } from "@/shared/lib/useLoadMore";
import { SettingsMenu } from "../../../../_components/SettingsMenu";
import {
  matchesVisibility,
  parseVisibilityFilter,
  VisibilityFilter,
  visibilityFilterLabel,
  type VisibilityFilterValue,
} from "./VisibilityFilter";
import { pagedFilterView } from "../_lib/pagedFilter";
import { mergeVisibleOrder } from "../_lib/visibleOrder";
import { BlockMenu } from "./BlockUser";
import { PlansTab } from "./PlansTab";
import { VisitMap } from "./VisitMap";

type Tab = "posts" | "collections" | "visits" | "plans" | "bookmarks";

const BASE_TABS: { value: Tab; label: string }[] = [
  { value: "posts", label: "게시물" },
  { value: "collections", label: "컬렉션" },
  { value: "visits", label: "방문" },
];
/** 일정(지난 일정, 방문 기록 포함)과 북마크는 본인만 볼 수 있어서 내 프로필에만 있습니다. */
const MY_TABS: { value: Tab; label: string }[] = [
  ...BASE_TABS,
  { value: "plans", label: "일정" },
  { value: "bookmarks", label: "북마크" },
];

export function ProfileScreen({ username }: { username: string }) {
  const { data: user, isPending, isError, error } = useUser(username);
  const params = useSearchParams();
  const router = useRouter();
  const pathname = usePathname();
  const [menuOpen, setMenuOpen] = useState(false);
  const startConversation = useStartConversation();
  const toast = useToast();
  /** 컬렉션 탭에서 순서를 바꾸는 중: 그동안 공개 범위 필터를 막음 (#585) */
  const [orderEditing, setOrderEditing] = useState(false);

  if (isPending) return <Skeleton className="h-dvh rounded-none" />;
  if (isError) return <ErrorState message={errorMessage(error)} />;

  const tabs = user.isMe ? MY_TABS : BASE_TABS;
  const tab = tabs.find((t) => t.value === params.get("tab"))?.value ?? "posts";
  /** 공개 범위 필터: 내 프로필의 게시물 · 컬렉션 탭에서만 */
  const showFilter = user.isMe && (tab === "posts" || tab === "collections");
  const vis = showFilter ? parseVisibilityFilter(params.get("vis")) : "ALL";
  const setVis = (v: VisibilityFilterValue) =>
    router.replace(`${pathname}?tab=${tab}${v === "ALL" ? "" : `&vis=${v}`}`, { scroll: false });
  /** 방문 탭: 기록(목록) ↔ 지도 */
  const visitView = params.get("view") === "map" ? "map" : "list";
  const setVisitView = (v: "list" | "map") =>
    router.replace(`${pathname}?tab=visits${v === "map" ? "&view=map" : ""}`, { scroll: false });

  return (
    <div>
      {user.isMe ? (
        // 내 프로필: 영문 라벨 + 아이디(Inter) 제목. 아이디 옆 ⌄와 오른쪽 ≡은 계정 메뉴를 엽니다.
        <header className="sticky top-0 z-30 bg-bg">
          <PageHeader
            label="Profile"
            variant="latin"
            title={user.username}
            titleAddon={
              <button
                type="button"
                onClick={() => setMenuOpen(true)}
                aria-label="계정 메뉴 열기"
                aria-haspopup="dialog"
                className="inline-flex size-7 items-center justify-center rounded-full text-ink-sub active:bg-fill"
              >
                <ChevronDown size={18} strokeWidth={2} />
              </button>
            }
            right={
              <button
                type="button"
                onClick={() => setMenuOpen(true)}
                aria-label="메뉴"
                aria-haspopup="dialog"
                aria-expanded={menuOpen}
                className="inline-flex size-10 items-center justify-center rounded-full text-ink active:bg-fill"
              >
                <Menu size={23} strokeWidth={1.7} />
              </button>
            }
          />
        </header>
      ) : (
        // 다른 회원: 오른쪽 ⋯ 메뉴에서 차단하기 · 차단 해제 (#179)
        <TopBar title={user.username} right={<BlockMenu user={user} />} />
      )}
      <section className="px-5 pt-2">
        <div className="flex items-center gap-4">
          <Avatar src={user.profileImageUrl} name={user.username} size={72} />
          <div className="min-w-0 flex-1">
            <div className="flex items-center gap-1.5">
              <h2 className="truncate text-[20px] font-bold">{user.username}</h2>
              {user.isCreator && <Badge>크리에이터</Badge>}
            </div>
            <div className="mt-1 flex gap-3 text-[13px]">
              <span>
                게시물 <b>{user.postCount}</b>
              </span>
              {/* 차단한 회원은 팔로워 · 팔로잉 목록으로 들어가지 않고 숫자만 보여 줌 */}
              {user.isBlocked ? (
                <>
                  <span>
                    팔로워 <b>{user.followerCount.toLocaleString()}</b>
                  </span>
                  <span>
                    팔로잉 <b>{user.followingCount.toLocaleString()}</b>
                  </span>
                </>
              ) : (
                <>
                  <Link href={routes.follows(user.username, "followers")}>
                    팔로워 <b>{user.followerCount.toLocaleString()}</b>
                  </Link>
                  <Link href={routes.follows(user.username, "following")}>
                    팔로잉 <b>{user.followingCount.toLocaleString()}</b>
                  </Link>
                </>
              )}
            </div>
          </div>
        </div>
        {/* 이름(한글 가능, 없을 수 있음)은 여기에만 보여 줍니다. 피드 · 댓글 등 다른 화면에는 아이디만 보입니다 */}
        {user.name && <p className="mt-3 text-[14px] font-bold">{user.name}</p>}
        <p className={cn("text-[14px] leading-relaxed whitespace-pre-line text-ink-sub", user.name ? "mt-0.5" : "mt-3")}>{user.bio}</p>
        <div className="mt-4">
          {user.isMe ? (
            <div className="grid grid-cols-2 gap-2">
              <ButtonLink href={routes.editProfile()} variant="secondary" size="md">
                프로필 편집
              </ButtonLink>
              <Button variant="secondary" size="md" onClick={() => setMenuOpen(true)}>
                계정 설정
              </Button>
            </div>
          ) : user.isBlocked ? (
            // 내가 차단한 회원: 팔로우 · 메시지 대신 [차단 해제]만 (#179). 누르면 확인 창 (#256)
            <UnblockButton username={user.username} block />
          ) : (
            <div className="grid grid-cols-2 gap-2">
              <FollowButton user={user} size="md" block />
              <Button
                variant="secondary"
                size="md"
                disabled={startConversation.isPending}
                onClick={() =>
                  startConversation.mutate(user.username, {
                    onSuccess: (c) => router.push(routes.conversation(c.id)),
                    // 차단한 회원(409 '차단을 해제한 뒤 다시 시도해 주세요') 등 서버 문구를 그대로 보여 줌 (#256)
                    onError: (err) => toast({ message: errorMessage(err) }),
                  })
                }
              >
                메시지
              </Button>
            </div>
          )}
        </div>
      </section>

      {user.isBlocked ? (
        // 차단한 회원은 게시물 · 컬렉션 · 방문을 불러오지 않음 (서버도 빈 목록을 줌, #179)
        <EmptyState
          className="mt-5 border-t border-line"
          title="차단한 계정이에요"
          description="차단을 해제하면 게시물과 컬렉션을 다시 볼 수 있어요."
        />
      ) : (
        <>
          <div className="mt-5 flex items-center gap-2 border-b border-line px-5">
            <Tabs
              items={tabs}
              value={tab}
              onChange={(t) => router.replace(`${pathname}?tab=${t}`, { scroll: false })}
              className="min-w-0 flex-1"
            />
            {showFilter && <VisibilityFilter value={vis} onChange={setVis} disabled={orderEditing} />}
            {tab === "visits" && (
              <Chip
                className="shrink-0"
                selected={visitView === "map"}
                onClick={() => setVisitView(visitView === "map" ? "list" : "map")}
                icon={visitView === "map" ? <List size={14} /> : <MapIcon size={14} />}
              >
                {visitView === "map" ? "기록" : "지도"}
              </Chip>
            )}
          </div>

          {tab === "posts" && <PostsTab username={username} isMe={user.isMe} vis={vis} />}
          {tab === "collections" && (
            <CollectionsTab username={username} isMe={user.isMe} vis={vis} onOrderEditingChange={setOrderEditing} />
          )}
          {tab === "visits" && (visitView === "map" ? <VisitMap user={user} /> : <VisitList user={user} />)}
          {tab === "plans" && user.isMe && <PlansTab />}
          {tab === "bookmarks" && user.isMe && <BookmarksTab />}
        </>
      )}

      {user.isMe && (
        <SideSheet open={menuOpen} onClose={() => setMenuOpen(false)} title={`${user.username}님의 계정`}>
          <SettingsMenu onNavigate={() => setMenuOpen(false)} />
        </SideSheet>
      )}
    </div>
  );
}

function PostsTab({ username, isMe, vis }: { username: string; isMe: boolean; vis: VisibilityFilterValue }) {
  const query = useUserPosts(username);
  // 그리드 맨 아래가 보이면 다음 페이지를 불러옴 (피드 목록과 같은 무한 스크롤)
  const loadMoreRef = useLoadMore(query);
  const all = query.data?.pages.flatMap((p) => p.items) ?? [];
  if (query.isPending) return <Skeleton className="m-5 h-40" />;
  const posts = all.filter((p) => matchesVisibility(vis, p.visibility));
  // 받은 페이지가 모두 걸러져도 다음 페이지가 있으면 빈 화면 대신 계속 불러옴 (감지 div를 남겨 둠)
  const view = pagedFilterView(posts.length, query.hasNextPage);
  if (view === "searching") return <PageSearching loadMoreRef={loadMoreRef} />;
  if (view === "empty") {
    return <EmptyState title={all.length === 0 ? "아직 게시물이 없어요" : `${visibilityFilterLabel(vis)} 게시물이 없어요`} />;
  }
  return (
    <div className="pt-0.5">
      {vis !== "ALL" && (
        <p className="px-5 pt-2.5 pb-2 text-[13px] text-ink-sub">
          {visibilityFilterLabel(vis)} 게시물 <b className="text-ink">{posts.length}</b>
        </p>
      )}
      <PostGrid posts={posts} showVisibility={isMe} />
      <div ref={loadMoreRef} className="h-4" />
      {query.isFetchingNextPage && <Skeleton className="m-5 h-20" />}
    </div>
  );
}

function CollectionsTab({
  username,
  isMe,
  vis,
  onOrderEditingChange,
}: {
  username: string;
  isMe: boolean;
  vis: VisibilityFilterValue;
  onOrderEditingChange: (editing: boolean) => void;
}) {
  const { data, isPending, isError, refetch } = useUserCollections(username);
  // 순서를 바꾸던 중 다른 탭으로 가면(이 탭이 사라지면) 필터 막기를 풂
  useEffect(() => () => onOrderEditingChange(false), [onOrderEditingChange]);
  if (isError) return <ErrorState message="컬렉션을 불러오지 못했어요." onRetry={() => void refetch()} />;
  if (isPending) return <Skeleton className="m-5 h-40" />;
  // 본인에게는 목록이 비어 있어도 만들기 버튼을 보여 줌 (#146)
  const create = isMe && (
    <ButtonLink href={routes.newCollection()} variant="secondary" size="md" block icon={<Plus size={17} />}>
      컬렉션 만들기
    </ButtonLink>
  );
  if (!data?.length) {
    return (
      <EmptyState
        title={isMe ? "아직 컬렉션이 없어요" : "공개 컬렉션이 없어요"}
        description={isMe ? "저장한 장소를 주제별로 묶어 보세요." : undefined}
      >
        {create}
      </EmptyState>
    );
  }
  const collections = data.filter((c) => matchesVisibility(vis, c.visibility));
  if (!collections.length) {
    return <EmptyState title={`${visibilityFilterLabel(vis)} 컬렉션이 없어요`}>{create}</EmptyState>;
  }
  if (isMe) {
    // 본인만 순서를 바꿈. 필터로 일부만 보이면 숨겨진 컬렉션은 제자리에 둔 전체 순서를 보냄 (#585)
    const allIds = data.map((c) => c.id);
    return (
      <div className="px-5">
        <div className="pt-3">{create}</div>
        <CollectionOrderEditor
          collections={collections}
          title={`${vis === "ALL" ? "내 컬렉션" : `내 컬렉션 · ${visibilityFilterLabel(vis)}`} ${collections.length}`}
          toSave={(visibleIds) => mergeVisibleOrder(allIds, visibleIds)}
          onEditingChange={onOrderEditingChange}
        />
      </div>
    );
  }
  return (
    <div className="px-5">
      <p className="pt-3 text-[13px] font-bold">
        {username}님의 공개 컬렉션 {collections.length}
      </p>
      <div className="divide-y divide-line">
        {collections.map((c) => (
          <CollectionCard key={c.id} collection={c} />
        ))}
      </div>
    </div>
  );
}

/** 내가 북마크한 게시물 (#420): 북마크한 시각 최신순 그리드. 해제는 게시물 화면에서 */
function BookmarksTab() {
  const query = useBookmarkedPosts();
  const loadMoreRef = useLoadMore(query);
  if (query.isPending) return <Skeleton className="m-5 h-40" />;
  if (query.isError) return <ErrorState message={errorMessage(query.error)} />;
  const posts = query.data.pages.flatMap((p) => p.items);
  if (posts.length === 0) {
    return <EmptyState title="저장한 게시물이 없어요" description="게시물의 '글 저장'을 누르면 여기에 모여요." />;
  }
  return (
    <div className="pt-0.5">
      <PostGrid posts={posts} />
      <div ref={loadMoreRef} className="h-4" />
      {query.isFetchingNextPage && <Skeleton className="m-5 h-20" />}
    </div>
  );
}

/**
 * 방문 탭의 기록(목록) 보기: 장소를 연결한 게시물을 최신순으로 보여 줍니다.
 * 지도 보기(VisitMap)와 같은 데이터(게시물에 연결된 장소)입니다.
 */
function VisitList({ user }: { user: User }) {
  const query = useUserPosts(user.username);
  const loadMoreRef = useLoadMore(query);
  if (query.isPending) return <Skeleton className="m-5 h-40" />;
  const posts = (query.data?.pages.flatMap((p) => p.items) ?? []).filter((p) => p.places.length > 0);
  // 장소가 연결된 게시물이 뒤 페이지에만 있을 수 있어 PostsTab과 같은 기준으로 계속 불러옴
  const view = pagedFilterView(posts.length, query.hasNextPage);
  if (view === "searching") return <PageSearching loadMoreRef={loadMoreRef} />;
  if (view === "empty") {
    return (
      <EmptyState
        title="아직 방문 기록이 없어요"
        description={user.isMe ? "게시물 사진에 장소를 연결하면 여기에 쌓여요." : undefined}
      />
    );
  }
  const placeCount = new Set(posts.flatMap((p) => p.places.map((pl) => pl.id))).size;
  return (
    <div>
      <p className="px-5 pt-3 pb-1 text-[13px] text-ink-sub">
        게시물에 남긴 장소 <b className="text-ink">{placeCount}</b>곳 · 게시물 <b className="text-ink">{posts.length}</b>개
      </p>
      <ul className="divide-y divide-line">
        {posts.map((post) => (
          <li key={post.id}>
            <PostPlaceRow post={post} showAuthor={false} />
          </li>
        ))}
      </ul>
      <div ref={loadMoreRef} className="h-4" />
      {query.isFetchingNextPage && <Skeleton className="m-5 h-20" />}
    </div>
  );
}

/**
 * 걸러진 결과가 아직 없지만 다음 페이지가 있을 때: 감지 div가 화면에 보이므로 다음 페이지를 바로 부르고,
 * 받은 페이지도 모두 걸러지면 다시 불러오는 식으로 맞는 게 나오거나 페이지가 끝날 때까지 이어짐
 */
function PageSearching({ loadMoreRef }: { loadMoreRef: RefCallback<HTMLDivElement> }) {
  return (
    <div>
      <Skeleton className="m-5 h-40" />
      <div ref={loadMoreRef} className="h-4" />
    </div>
  );
}
