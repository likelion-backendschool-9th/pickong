import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { createElement, type ReactNode } from "react";
import { renderToStaticMarkup } from "react-dom/server";
import { beforeEach, describe, expect, it, vi } from "vitest";
import type { CollectionDetail } from "@/entities/collection";
import { ApiError } from "@/shared/api/errors";
import { CollectionDetailScreen } from "./CollectionDetailScreen";

function renderDetail() {
  return renderToStaticMarkup(createElement(
    QueryClientProvider,
    { client: new QueryClient() },
    createElement(CollectionDetailScreen, { id: "col-1" }),
  ));
}

const state = vi.hoisted(() => ({
  collection: {
    data: undefined as CollectionDetail | undefined,
    isPending: false,
    isError: false,
    error: null as unknown,
    isSignedIn: true,
  },
}));

vi.mock("next/link", () => ({
  default: ({ href, children, ...rest }: { href: string; children?: ReactNode }) => createElement("a", { href, ...rest }, children),
}));
vi.mock("next/navigation", () => ({ useRouter: () => ({ back: vi.fn(), push: vi.fn(), replace: vi.fn() }) }));
vi.mock("@/shared/ui/Toast", () => ({ useToast: () => vi.fn() }));
vi.mock("@/entities/collection", async (importOriginal) => ({
  ...await importOriginal<typeof import("@/entities/collection")>(),
  useCollection: () => state.collection,
  useReorderCollectionPlaces: () => ({ mutate: vi.fn(), reset: vi.fn(), isPending: false, isError: false, error: null }),
}));

const detail = (patch: Partial<CollectionDetail>): CollectionDetail => ({
  id: "col-1",
  owner: { id: "owner", username: "seller", nickname: "판매자", profileImageUrl: null },
  title: "현재 제목",
  description: "",
  coverImageUrl: null,
  visibility: "PUBLIC",
  pinColor: "GREEN",
  pinIcon: null,
  isListed: true,
  placeCount: 4,
  isMine: false,
  price: 1900,
  isPurchased: false,
  purchaseId: null,
  saleStatus: "ON_SALE",
  isLocked: true,
  places: [],
  lockedPlaceCount: 2,
  canPurchase: false,
  ratingAverage: null,
  ratingCount: 0,
  salesCount: 0,
  myRating: null,
  ...patch,
});

beforeEach(() => {
  state.collection = { data: detail({}), isPending: false, isError: false, error: null, isSignedIn: false };
});

describe("컬렉션 상세의 구매 연결", () => {
  it("ACTIVE 구매자는 미리보기를 유지하고 스냅샷으로 이동한다", () => {
    state.collection.data = detail({ isPurchased: true, purchaseId: "15" });
    const html = renderDetail();
    expect(html).toContain("구매함");
    expect(html).toContain("별점 없음");
    expect(html).toContain("판매 0");
    expect(html).toContain("내 별점");
    expect(html).toContain("구매 콘텐츠 보기");
    expect(html).toContain('href="/purchases/15/snapshot"');
    expect(html).toContain("구매한 내용은 구매 당시 스냅샷에서 볼 수 있어요");
    expect(html).not.toContain("구매 기능 준비 중");
  });

  it("서버가 구매 가능이라고 하면 결제 화면으로 가고, 아니면 준비 중을 유지한다", () => {
    state.collection = { data: detail({ canPurchase: true }), isPending: false, isError: false, error: null, isSignedIn: true };
    const open = renderDetail();
    expect(open).toContain("구매하기");
    expect(open).toContain('href="/checkout/col-1"');
    state.collection = { data: detail({ canPurchase: false }), isPending: false, isError: false, error: null, isSignedIn: true };
    expect(renderDetail()).toContain("구매 기능 준비 중");
  });

  it("소유자와 판매 중지 컬렉션은 구매 버튼을 열지 않는다", () => {
    state.collection = { data: detail({ isMine: true, canPurchase: false }), isPending: false, isError: false, error: null, isSignedIn: true };
    expect(renderDetail()).toContain("내 컬렉션은 구매할 수 없어요");
    state.collection = { data: detail({ saleStatus: "PAUSED", canPurchase: false }), isPending: false, isError: false, error: null, isSignedIn: true };
    const paused = renderDetail();
    expect(paused).toContain("지금은 판매하지 않아요");
    expect(paused).not.toContain("구매하기");
  });

  it("판매 버전 링크는 유료 컬렉션의 소유자에게만 보인다 (#290)", () => {
    state.collection = { data: detail({ isMine: true, isLocked: false }), isPending: false, isError: false, error: null, isSignedIn: true };
    expect(renderDetail()).toContain('href="/collections/col-1/versions"');
    state.collection = { data: detail({}), isPending: false, isError: false, error: null, isSignedIn: true };
    expect(renderDetail()).not.toContain("/versions");
  });

  it("미구매자와 환불된 구매자는 준비 중 버튼을 유지한다", () => {
    state.collection.isSignedIn = true;
    const html = renderDetail();
    expect(html).toContain("구매 기능 준비 중");
    expect(html).toContain("공개된 미리보기 장소만 볼 수 있어요");
    expect(html).not.toContain("구매 콘텐츠 보기");
    expect(html).not.toContain("/purchases/");
  });

  it("로딩과 오류를 구분한다", () => {
    state.collection = { ...state.collection, data: undefined, isPending: true };
    expect(renderDetail()).not.toContain("현재 제목");
    state.collection = { ...state.collection, data: undefined, isPending: false, isError: true, error: new ApiError(500, "INTERNAL", "상세를 불러오지 못했어요") };
    expect(renderDetail()).toContain("상세를 불러오지 못했어요");
  });
});
