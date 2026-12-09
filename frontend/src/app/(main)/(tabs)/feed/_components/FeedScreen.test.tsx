// @vitest-environment happy-dom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { act, cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { HOME_RESELECT_EVENT } from "@/shared/lib/events";
import { feedViewKey, resetFeedViewMemory, saveFeedScroll } from "../_lib/feedViewMemory";

const requests: { tab: string }[] = [];
vi.mock("@/shared/api/http", () => ({
  http: {
    get: vi.fn(async (_path: string, opts: { query: { tab: string } }) => {
      requests.push({ tab: opts.query.tab });
      await new Promise((r) => setTimeout(r, 30));
      return { feeds: [], nextCursor: null };
    }),
  },
}));
vi.mock("next/navigation", () => ({
  useSearchParams: () => new URLSearchParams(),
  useRouter: () => ({ replace: () => {} }),
  usePathname: () => "/feed",
}));
vi.mock("next/link", () => ({ default: ({ children }: { children: React.ReactNode }) => <a>{children}</a> }));
vi.mock("./FeedMap", () => ({ FeedMap: () => null }));
vi.mock("./NotificationBell", () => ({ NotificationBell: () => null }));
vi.mock("./RegionDropdown", () => ({ RegionDropdown: () => null }));
vi.mock("@/widgets/post-card", () => ({ PostCard: () => null }));

import { FeedScreen } from "./FeedScreen";

const scrollTo = vi.fn();
const wait = (ms: number) => act(async () => { await new Promise((r) => setTimeout(r, ms)); });
const setScrollY = (y: number) => Object.defineProperty(window, "scrollY", { value: y, configurable: true });
const mount = (client = new QueryClient()) =>
  render(<QueryClientProvider client={client}><FeedScreen /></QueryClientProvider>);

beforeEach(() => {
  requests.length = 0;
  scrollTo.mockClear();
  resetFeedViewMemory();
  window.scrollTo = scrollTo as unknown as typeof window.scrollTo;
  Object.defineProperty(document.documentElement, "scrollHeight", { value: 5000, configurable: true });
  Object.defineProperty(window, "innerHeight", { value: 800, configurable: true });
  setScrollY(0);
});
afterEach(cleanup);

describe("피드 홈 탭 재탭 (#612)", () => {
  it("맨 위에서 홈을 누르면 새로고침을 한 번만 함 (반복하지 않음)", async () => {
    mount();
    await wait(200);
    expect(requests).toHaveLength(1);

    await act(async () => { window.dispatchEvent(new Event(HOME_RESELECT_EVENT)); });
    await wait(1500);
    expect(requests).toHaveLength(2);
  });

  it("스크롤돼 있으면 맨 위로만 올리고 새로고침하지 않음", async () => {
    mount();
    await wait(200);
    scrollTo.mockClear();
    setScrollY(900);

    await act(async () => { window.dispatchEvent(new Event(HOME_RESELECT_EVENT)); });
    await wait(500);
    expect(scrollTo).toHaveBeenCalledWith({ top: 0, behavior: "smooth" });
    expect(requests).toHaveLength(1);
  });
});

describe("피드 보던 곳 기억 (#612)", () => {
  it("돌아오면 마지막으로 보던 탭으로 시작함", async () => {
    const client = new QueryClient();
    const first = mount(client);
    await wait(200);
    fireEvent.click(screen.getByText("추천"));
    await wait(200);
    first.unmount();

    requests.length = 0;
    mount(client);
    await wait(100);
    // 요청이 0개여도 통과하지 않도록 개수도 확인
    expect(requests.length).toBeGreaterThan(0);
    expect(requests.every((r) => r.tab === "recommended")).toBe(true);
  });

  it("돌아오면 그 탭에서 보던 위치로 이동함", async () => {
    const client = new QueryClient();
    const first = mount(client);
    await wait(200);
    saveFeedScroll(feedViewKey("following"), 1200);
    first.unmount();

    scrollTo.mockClear();
    mount(client);
    await wait(100);
    expect(scrollTo).toHaveBeenCalledWith(0, 1200);
  });

  it("기억한 위치에 못 닿을 만큼 목록이 짧으면 맨 위", async () => {
    const client = new QueryClient();
    const first = mount(client);
    await wait(200);
    saveFeedScroll(feedViewKey("following"), 9000);
    first.unmount();

    scrollTo.mockClear();
    mount(client);
    await wait(100);
    expect(scrollTo).toHaveBeenCalledWith(0, 0);
  });
});
