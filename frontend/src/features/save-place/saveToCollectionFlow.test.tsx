// @vitest-environment happy-dom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { createElement, type ReactNode } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { ToastProvider } from "@/shared/ui/Toast";
import { CollectionAddSheet } from "./CollectionAddSheet";
import { SavePlaceSheet } from "./SavePlaceSheet";

/**
 * 찜콩 → 컬렉션 담기 흐름 (#548, #564).
 * fetch만 가짜 서버로 바꾸고 시트 · 훅 · API 클라이언트는 실제 코드를 씁니다. 요청 경로와 본문까지 확인합니다.
 */

vi.mock("next/link", () => ({
  default: ({ href, children, ...rest }: { href: string; children?: ReactNode }) => createElement("a", { href, ...rest }, children),
}));

interface Call {
  method: string;
  path: string;
  body: unknown;
}

const server = {
  /** GET /saved-places가 돌려줄 내 저장 장소 */
  saved: [] as { id: string; placeId: string; copiedFromPlaceId: string | null }[],
  /** 남의 CUSTOM 장소: 저장하면 이 id의 복제본이 생깁니다 (#509) */
  copies: {} as Record<string, string>,
  /** 담기 요청이 실패할 컬렉션 */
  failingCollections: new Set<string>(),
  calls: [] as Call[],
};

const collections = [
  { id: "c1", title: "성수 카페" },
  { id: "c2", title: "주말 산책" },
];

const json = (status: number, body: unknown) =>
  new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json" } });

const placeDto = (id: string) => ({
  id,
  name: id,
  address: null,
  region: null,
  lat: 37.5,
  lng: 127,
  category: "CAFE",
  isCustom: false,
  visibility: "PUBLIC",
  description: null,
  imageUrl: null,
  businessHours: null,
});

const collectionDto = ({ id, title }: { id: string; title: string }) => ({
  id,
  owner: { id: "me", username: "me", nickname: "me", profileImageUrl: null },
  title,
  description: null,
  coverImageUrl: null,
  visibility: "PRIVATE",
  pinColor: "LIME",
  pinIcon: null,
  isListed: false,
  placeCount: 0,
  isMine: true,
  price: null,
  isPurchased: false,
  isLocked: false,
});

/** 원래 장소 id로 내 저장 기록 찾기 (복제본이면 원본 id로도 찾음) */
const findSaved = (placeId: string) =>
  server.saved.find((s) => s.placeId === placeId || s.copiedFromPlaceId === placeId);

function handle(method: string, path: string, body: unknown): Response {
  if (method === "GET" && path === "/me") {
    return json(200, { id: "me", username: "me", nickname: "me", profileImageUrl: null, bio: null, region: null, postCount: 0, followerCount: 0, followingCount: 0, isFollowing: false, isMe: true });
  }
  if (method === "GET" && path === "/me/default-visibility") return json(200, { post: "PUBLIC", collection: "PRIVATE" });
  if (method === "GET" && path === "/collections") return json(200, collections.map(collectionDto));
  if (method === "GET" && path === "/saved-places") {
    return json(
      200,
      server.saved.map((s) => ({
        id: s.id,
        place: placeDto(s.placeId),
        collectionIds: [],
        visitStatus: "WANT",
        memo: null,
        savedAt: "2026-12-08T00:00:00Z",
        source: { type: "SEARCH", refId: null, label: "" },
        copiedFromPlaceId: s.copiedFromPlaceId,
      })),
    );
  }
  if (method === "POST" && path === "/saved-places") {
    const { placeIds } = body as { placeIds: string[] };
    const result = { createdPlaceIds: [] as string[], linkedPlaceIds: [] as string[] };
    for (const placeId of placeIds) {
      if (findSaved(placeId)) {
        result.linkedPlaceIds.push(placeId);
        continue;
      }
      const copy = server.copies[placeId];
      server.saved.push({ id: `saved-${placeId}`, placeId: copy ?? placeId, copiedFromPlaceId: copy ? placeId : null });
      result.createdPlaceIds.push(placeId);
    }
    return json(201, result);
  }
  const items = path.match(/^\/collections\/([^/]+)\/items$/);
  if (method === "POST" && items) {
    if (server.failingCollections.has(items[1])) return json(500, { code: "INTERNAL_ERROR", message: "컬렉션에 담지 못했어요" });
    return json(200, collectionDto(collections.find((c) => c.id === items[1])!));
  }
  return json(404, { code: "NOT_FOUND", message: `${method} ${path}` });
}

const posts = (path: string) => server.calls.filter((c) => c.method === "POST" && c.path === path);
const itemPosts = () => server.calls.filter((c) => c.method === "POST" && c.path.endsWith("/items"));

beforeEach(() => {
  server.saved = [];
  server.copies = {};
  server.failingCollections = new Set();
  server.calls = [];
  vi.stubGlobal(
    "fetch",
    vi.fn(async (url: string, init: RequestInit = {}) => {
      const method = init.method ?? "GET";
      const path = new URL(url, "http://localhost").pathname.replace(/^\/api\/v1/, "");
      const body = typeof init.body === "string" ? JSON.parse(init.body) : undefined;
      server.calls.push({ method, path, body });
      return handle(method, path, body);
    }),
  );
});

function renderWithProviders(ui: ReactNode) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false }, mutations: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <ToastProvider>{ui}</ToastProvider>
    </QueryClientProvider>,
  );
}

const place = (id: string) => ({ id, name: `장소 ${id}`, region: "성수" });

/** 장소 하나를 찜콩해 컬렉션 단계까지 갑니다 */
async function openSingleSave(placeId = "p1") {
  const onClose = vi.fn();
  const onSaved = vi.fn();
  renderWithProviders(<SavePlaceSheet open onClose={onClose} onSaved={onSaved} places={[place(placeId)]} />);
  await screen.findByText("컬렉션에도 담을까요?");
  return { onClose, onSaved };
}

async function pickCollections(...titles: string[]) {
  for (const title of titles) fireEvent.click(await screen.findByText(title));
}

describe("SavePlaceSheet: 저장 뒤 컬렉션 담기 단계", () => {
  it("장소 하나는 시트를 열면 바로 저장하고, 성공하면 컬렉션 단계로 넘어간다", async () => {
    await openSingleSave();

    expect(posts("/saved-places")).toEqual([{ method: "POST", path: "/saved-places", body: expect.objectContaining({ placeIds: ["p1"], collectionIds: [] }) }]);
    expect(screen.getByText("내 지도에 저장했어요")).toBeTruthy();
    expect(screen.getByText("장소 p1")).toBeTruthy();
  });

  it("여러 장소는 고른 장소를 저장한 뒤 함께 담을 컬렉션 단계로 넘어간다", async () => {
    renderWithProviders(<SavePlaceSheet open onClose={vi.fn()} places={[place("p1"), place("p2")]} />);

    fireEvent.click(await screen.findByRole("button", { name: "선택한 2곳 저장" }));

    await screen.findByText("컬렉션에도 담을까요?");
    expect(screen.getByText("내 지도에 저장한 2곳을 함께 담아요")).toBeTruthy();
    expect(posts("/saved-places")[0].body).toMatchObject({ placeIds: ["p1", "p2"], collectionIds: [] });
  });

  it("[컬렉션에 담기]는 고른 컬렉션마다 POST /collections/{id}/items를 보내고, 성공하면 토스트 후 닫는다", async () => {
    const { onClose, onSaved } = await openSingleSave();
    await pickCollections("성수 카페", "주말 산책");

    fireEvent.click(screen.getByRole("button", { name: "컬렉션에 담기" }));

    await screen.findByText("컬렉션 2곳에 담았어요");
    expect(itemPosts()).toEqual([
      { method: "POST", path: "/collections/c1/items", body: { placeIds: ["p1"] } },
      { method: "POST", path: "/collections/c2/items", body: { placeIds: ["p1"] } },
    ]);
    expect(onClose).toHaveBeenCalledTimes(1);
    expect(onSaved).toHaveBeenCalledWith({ createdPlaceIds: ["p1"], linkedPlaceIds: [] });
  });

  it("[건너뛰기]는 담기 요청 없이 닫고, 저장은 그대로 둔다", async () => {
    const { onClose, onSaved } = await openSingleSave();
    await pickCollections("성수 카페");

    fireEvent.click(screen.getByRole("button", { name: "건너뛰기" }));

    expect(onClose).toHaveBeenCalledTimes(1);
    expect(onSaved).toHaveBeenCalledWith({ createdPlaceIds: ["p1"], linkedPlaceIds: [] });
    expect(itemPosts()).toEqual([]);
    expect(posts("/saved-places")).toHaveLength(1);
    expect(server.saved.map((s) => s.placeId)).toEqual(["p1"]);
  });

  it("일부 컬렉션만 실패하면 오류를 보여 주고 열어 두며, 다시 누르면 모든 컬렉션에 다시 보낸다", async () => {
    server.failingCollections.add("c2");
    const { onClose } = await openSingleSave();
    await pickCollections("성수 카페", "주말 산책");

    fireEvent.click(screen.getByRole("button", { name: "컬렉션에 담기" }));

    await screen.findByText("컬렉션에 담지 못했어요");
    expect(onClose).not.toHaveBeenCalled();
    expect(screen.getByText("컬렉션에도 담을까요?")).toBeTruthy();
    expect(itemPosts().map((c) => c.path)).toEqual(["/collections/c1/items", "/collections/c2/items"]);

    server.failingCollections.clear();
    fireEvent.click(screen.getByRole("button", { name: "컬렉션에 담기" }));

    await waitFor(() => expect(onClose).toHaveBeenCalledTimes(1));
    expect(itemPosts().map((c) => c.path)).toEqual([
      "/collections/c1/items",
      "/collections/c2/items",
      "/collections/c1/items",
      "/collections/c2/items",
    ]);
    // 저장은 다시 하지 않습니다
    expect(posts("/saved-places")).toHaveLength(1);
  });

  it("남의 CUSTOM 장소를 저장하면 컬렉션 API에는 내 복제본 id를 보낸다 (#509)", async () => {
    server.copies = { "shared-1": "copy-1" };
    await openSingleSave("shared-1");
    await pickCollections("성수 카페");

    fireEvent.click(screen.getByRole("button", { name: "컬렉션에 담기" }));

    await screen.findByText("컬렉션 1곳에 담았어요");
    expect(itemPosts()).toEqual([{ method: "POST", path: "/collections/c1/items", body: { placeIds: ["copy-1"] } }]);
  });
});

describe("CollectionAddSheet: 이미 저장한 장소를 컬렉션에 담기", () => {
  it("[컬렉션에 담기]는 저장 요청 없이 담기만 하고 닫는다", async () => {
    server.saved = [{ id: "saved-p1", placeId: "p1", copiedFromPlaceId: null }];
    const onClose = vi.fn();
    renderWithProviders(<CollectionAddSheet open onClose={onClose} place={{ id: "p1", name: "장소 p1" }} />);
    await pickCollections("주말 산책");

    fireEvent.click(screen.getByRole("button", { name: "컬렉션에 담기" }));

    await waitFor(() => expect(onClose).toHaveBeenCalledTimes(1));
    expect(itemPosts()).toEqual([{ method: "POST", path: "/collections/c2/items", body: { placeIds: ["p1"] } }]);
    expect(posts("/saved-places")).toEqual([]);
  });
});
