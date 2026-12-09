// @vitest-environment happy-dom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { createElement, type ReactNode } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import type { Collection } from "@/entities/collection";
import { ToastProvider } from "@/shared/ui/Toast";
import { CollectionOrderEditor } from "./CollectionOrderEditor";

/**
 * 내 컬렉션 순서 변경 (#585): "순서 변경" → 옮기기 → "완료"에서 보내는 요청을 확인합니다.
 * fetch만 가짜로 바꾸고 훅 · API 클라이언트는 실제 코드를 씁니다.
 * 끌기는 jsdom류 환경에서 위치 계산이 안 되므로, 정렬 목록만 "위로" 버튼으로 onMove를 부르는 가짜로 바꿉니다.
 */

vi.mock("next/link", () => ({
  default: ({ href, children, ...rest }: { href: string; children?: ReactNode }) => createElement("a", { href, ...rest }, children),
}));

vi.mock("@/shared/ui/SortableList", () => ({
  SortableList: <T extends { id: string }>({
    items,
    onMove,
    renderItem,
    itemLabel,
  }: {
    items: T[];
    onMove: (activeId: string, overId: string) => void;
    renderItem: (item: T) => ReactNode;
    itemLabel: (item: T) => string;
  }) => (
    <ul>
      {items.map((item, i) => (
        <li key={item.id}>
          {renderItem(item)}
          {i > 0 && (
            <button type="button" onClick={() => onMove(item.id, items[i - 1].id)}>
              {itemLabel(item)} 위로
            </button>
          )}
        </li>
      ))}
    </ul>
  ),
}));

const dto = (id: string, visibility = "PRIVATE") => ({
  id,
  owner: { id: "me", username: "me", nickname: "me", profileImageUrl: null },
  title: `컬렉션 ${id}`,
  description: null,
  coverImageUrl: null,
  visibility,
  pinColor: "LIME",
  pinIcon: null,
  isListed: false,
  placeCount: 0,
  isMine: true,
  price: null,
  isPurchased: false,
  isLocked: false,
  ratingAverage: null,
  ratingCount: 0,
  salesCount: 0,
});

/** 화면이 받는 도메인 모델 (응답 DTO와 같은 값) */
const collection = (id: string): Collection => ({ ...dto(id), description: "", visibility: "PRIVATE", pinColor: "LIME" });

const calls: { method: string; path: string; body: unknown }[] = [];

beforeEach(() => {
  calls.length = 0;
  vi.stubGlobal(
    "fetch",
    vi.fn(async (url: string, init: RequestInit = {}) => {
      const method = init.method ?? "GET";
      const path = new URL(url, "http://localhost").pathname.replace(/^\/api\/v1/, "");
      const body = typeof init.body === "string" ? JSON.parse(init.body) : undefined;
      calls.push({ method, path, body });
      if (method === "PUT" && path === "/collections/reorder") {
        const ids = (body as { collectionIds: string[] }).collectionIds;
        return new Response(JSON.stringify(ids.map((id) => dto(id))), { status: 200, headers: { "Content-Type": "application/json" } });
      }
      return new Response(JSON.stringify({ code: "NOT_FOUND", message: path }), { status: 404, headers: { "Content-Type": "application/json" } });
    }),
  );
});

const reorderCalls = () => calls.filter((c) => c.method === "PUT" && c.path === "/collections/reorder");
const titles = () => screen.getAllByText(/^컬렉션 [a-z]$/).map((el) => el.textContent);

function renderEditor(props: Partial<Parameters<typeof CollectionOrderEditor>[0]> = {}) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false }, mutations: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <ToastProvider>
        <CollectionOrderEditor collections={["a", "b", "c"].map(collection)} {...props} />
      </ToastProvider>
    </QueryClientProvider>,
  );
}

describe("CollectionOrderEditor", () => {
  it("순서 변경 → 옮기기 → 완료하면 화면 순서대로 저장하고 순서 변경을 끝낸다", async () => {
    const onEditingChange = vi.fn();
    renderEditor({ onEditingChange });

    fireEvent.click(screen.getByRole("button", { name: "순서 변경" }));
    expect(onEditingChange).toHaveBeenLastCalledWith(true);
    fireEvent.click(screen.getByRole("button", { name: "컬렉션 c 위로" }));
    expect(titles()).toEqual(["컬렉션 a", "컬렉션 c", "컬렉션 b"]);
    fireEvent.click(screen.getByRole("button", { name: "완료" }));

    await waitFor(() => expect(onEditingChange).toHaveBeenLastCalledWith(false));
    expect(reorderCalls()).toEqual([{ method: "PUT", path: "/collections/reorder", body: { collectionIds: ["a", "c", "b"] } }]);
    expect(screen.getByRole("button", { name: "순서 변경" })).toBeTruthy();
  });

  it("toSave로 보낼 전체 순서를 만든다 (프로필 필터)", async () => {
    renderEditor({ toSave: (ids) => [...ids, "hidden"] });

    fireEvent.click(screen.getByRole("button", { name: "순서 변경" }));
    fireEvent.click(screen.getByRole("button", { name: "컬렉션 b 위로" }));
    fireEvent.click(screen.getByRole("button", { name: "완료" }));

    await waitFor(() => expect(reorderCalls()).toHaveLength(1));
    expect(reorderCalls()[0].body).toEqual({ collectionIds: ["b", "a", "c", "hidden"] });
  });

  it("바꾸지 않고 완료하거나 취소하면 요청하지 않는다", () => {
    renderEditor();

    fireEvent.click(screen.getByRole("button", { name: "순서 변경" }));
    fireEvent.click(screen.getByRole("button", { name: "완료" }));
    fireEvent.click(screen.getByRole("button", { name: "순서 변경" }));
    fireEvent.click(screen.getByRole("button", { name: "컬렉션 c 위로" }));
    fireEvent.click(screen.getByRole("button", { name: "취소" }));

    expect(reorderCalls()).toEqual([]);
    expect(titles()).toEqual(["컬렉션 a", "컬렉션 b", "컬렉션 c"]);
  });

  it("컬렉션이 하나뿐이면 순서 변경 버튼이 없다", () => {
    const client = new QueryClient();
    const { container } = render(
      <QueryClientProvider client={client}>
        <ToastProvider>
          <CollectionOrderEditor collections={[collection("a")]} />
        </ToastProvider>
      </QueryClientProvider>,
    );

    expect(screen.queryByRole("button", { name: "순서 변경" })).toBeNull();
    // 제목도 버튼도 없으면 빈 헤더 줄을 그리지 않음 (#593 리뷰): 목록이 첫 요소
    expect(container.firstElementChild?.firstElementChild?.className).toContain("divide-y");
  });
});
