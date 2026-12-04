"use client";

import { Search } from "lucide-react";
import { usePathname, useRouter, useSearchParams } from "next/navigation";
import { useEffect, useState } from "react";
import { CollectionCard } from "@/entities/collection";
import { UserRow } from "@/entities/user";
import { FollowButton } from "@/features/follow-user";
import { routes } from "@/shared/config/routes";
import { Tabs } from "@/shared/ui/controls";
import { itemCountLabel, PostThumb } from "@/entities/post";
import { EmptyState, Spinner } from "@/shared/ui/display";
import { Input } from "@/shared/ui/form";
import { TopBar } from "@/shared/ui/layout";
import { useSearch } from "./_api/searchApi";
import { parseSearchTab, receiveSearchParams, resolveSearch, searchParamsOf, selectSearchTab, type SearchTab } from "./_lib/searchQuery";

/**
 * 통합 검색: 게시물 / 사용자 / 컬렉션 → 각 상세 화면으로 연결. 장소는 지도에서 검색합니다(#365).
 * 원래 탭(`tab`)과 입력 그대로의 검색어(`q`)는 주소에 둡니다. 맨 앞에 `@`를 입력하면 사용자 탭으로 넘어가고,
 * 지우면 원래 탭으로 돌아갑니다(#371, 규칙은 `_lib/searchQuery.ts`).
 * 화면이 열린 채 바깥에서 주소가 바뀌면(링크 · 앞으로/뒤로 가기) 입력을 주소의 `q`로 맞춥니다.
 */
export function SearchScreen() {
  const router = useRouter();
  const pathname = usePathname();
  const params = useSearchParams();
  const tab = parseSearchTab(params.get("tab"));
  const [input, setInput] = useState(() => params.get("q") ?? "");
  // 입력이 멈추고 250ms 뒤의 값으로 검색하고 주소를 바꿉니다. 탭 표시는 입력을 바로 따라갑니다.
  const [settled, setSettled] = useState(input);
  // 화면이 요청했지만 아직 주소에 반영되지 않은 쿼리 문자열들. 바깥 변경과 가르는 데 씁니다.
  const [pending, setPending] = useState<string[]>([]);
  const current = params.toString();
  const [seen, setSeen] = useState(current);
  if (current !== seen) {
    // 주소가 바뀐 렌더에서 바로 맞춥니다(props가 바뀔 때 state를 맞추는 React 패턴).
    setSeen(current);
    const received = receiveSearchParams(pending, current);
    setPending(received.pending);
    if (received.external) {
      const q = params.get("q") ?? "";
      setInput(q);
      setSettled(q);
    }
  }
  const shown = resolveSearch(input, tab);
  const searched = resolveSearch(settled, tab);
  const { data, isFetching } = useSearch(searched.query, searched.activeTab);

  const replaceUrl = (nextTab: SearchTab, nextInput: string) => {
    const next = searchParamsOf(nextTab, nextInput);
    if (next !== current) {
      setPending((p) => [...p, next]);
      router.replace(`${pathname}?${next}`, { scroll: false });
    }
  };

  useEffect(() => {
    const t = setTimeout(() => {
      setSettled(input);
      const next = searchParamsOf(tab, input);
      if (next !== current) {
        setPending((p) => [...p, next]);
        router.replace(`${pathname}?${next}`, { scroll: false });
      }
    }, 250);
    return () => clearTimeout(t);
  }, [input, tab, current, pathname, router]);

  const onSelectTab = (value: SearchTab) => {
    const next = selectSearchTab(input, tab, value);
    setInput(next.input);
    setSettled(next.input);
    replaceUrl(next.tab, next.input);
  };

  // 탭이 막 바뀐 사이(입력은 @로 바뀌었는데 결과는 이전 탭)에는 이전 결과를 보여 주지 않습니다.
  const result = data && data.type === shown.activeTab && searched.activeTab === shown.activeTab ? data : undefined;

  return (
    <div>
      <TopBar title="검색" backHref={routes.feed()} />
      <div className="px-5">
        <div className="relative">
          <Search size={18} className="pointer-events-none absolute top-1/2 left-3.5 -translate-y-1/2 text-ink-faint" />
          <Input autoFocus type="search" value={input} onChange={(e) => setInput(e.target.value)} placeholder="게시물, 컬렉션 검색 · @아이디로 사용자 검색" aria-label="검색어" className="pl-10" />
          {isFetching && <Spinner className="absolute top-1/2 right-3.5 size-4 -translate-y-1/2" />}
        </div>
      </div>
      <div className="mt-2 border-b border-line px-5">
        <Tabs
          size="sm"
          items={[
            { value: "post", label: "게시물" },
            { value: "user", label: "사용자" },
            { value: "collection", label: "컬렉션" },
          ]}
          value={shown.activeTab}
          onChange={onSelectTab}
        />
      </div>

      <div className="px-5 pb-8">
        {!shown.query ? (
          <p className="py-10 text-center text-[13px] text-ink-sub">
            {shown.mention ? "@ 뒤에 아이디를 입력하면 사용자를 찾아요" : "예: 성수 카페, 저녁 산책 · @아이디로 사용자 검색"}
          </p>
        ) : result && result.items.length === 0 ? (
          <EmptyState title="검색 결과가 없어요" description="다른 검색어나 탭을 확인해 보세요." />
        ) : result?.type === "user" ? (
          <ul className="pt-2">
            {result.items.map((u) => (
              <li key={u.id}>
                <UserRow user={u} trailing={<FollowButton user={u} />} />
              </li>
            ))}
          </ul>
        ) : result?.type === "post" ? (
          <ul className="divide-y divide-line">
            {result.items.map((p) => (
              <li key={p.id}>
                <button type="button" onClick={() => router.push(routes.post(p.id))} className="flex w-full items-center gap-3 py-3 text-left">
                  <PostThumb post={p} sizes="64px" className="size-16 shrink-0 rounded-lg" />
                  <div className="min-w-0">
                    <p className="line-clamp-2 text-[14px] font-bold">{p.previewText.split("\n")[0]}</p>
                    <p className="mt-0.5 text-[12px] text-ink-sub">
                      {p.author.username} · {itemCountLabel(p)} · 장소 {p.places.length}곳
                    </p>
                  </div>
                </button>
              </li>
            ))}
          </ul>
        ) : result?.type === "collection" ? (
          <div className="divide-y divide-line">
            {result.items.map((c) => (
              <CollectionCard key={c.id} collection={c} />
            ))}
          </div>
        ) : null}
      </div>
    </div>
  );
}
