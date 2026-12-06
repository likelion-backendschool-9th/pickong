import { createElement } from "react";
import { renderToStaticMarkup } from "react-dom/server";
import { QueryClient, type MutationOptions, type UseQueryOptions } from "@tanstack/react-query";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { ApiError } from "@/shared/api/errors";
import { useMapSettings, useSaveMapSettings, type MapSettings } from "./mapSettingsApi";

const captured = vi.hoisted(() => ({
  client: null as QueryClient | null,
  query: null as UseQueryOptions<MapSettings> | null,
  mutation: null as MutationOptions<MapSettings, Error, MapSettings, { previous?: MapSettings }> | null,
}));
const http = vi.hoisted(() => ({ get: vi.fn(), patch: vi.fn() }));

vi.mock("@/shared/api/http", () => ({ http }));
vi.mock("@tanstack/react-query", async (load) => {
  const original = await load<typeof import("@tanstack/react-query")>();
  return {
    ...original,
    useQueryClient: () => captured.client,
    useQuery: (options: UseQueryOptions<MapSettings>) => {
      captured.query = options;
      return {};
    },
    useMutation: (options: typeof captured.mutation) => {
      captured.mutation = options;
      return {};
    },
  };
});

const key = ["me", "map-settings"];
const serverError = new ApiError(500, "INTERNAL_ERROR", "잠시 후 다시 시도해 주세요.");

function render(hook: () => unknown) {
  function Probe() {
    hook();
    return null;
  }
  renderToStaticMarkup(createElement(Probe));
}

function save(settings: MapSettings) {
  render(useSaveMapSettings);
  const client = captured.client!;
  return client.getMutationCache().build(client, captured.mutation!).execute(settings);
}

beforeEach(() => {
  captured.client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  http.get.mockReset();
  http.patch.mockReset();
});
afterEach(() => captured.client?.clear());

describe("useMapSettings", () => {
  it("불러오기 전에는 기본값(내 장소 + 게시물 장소)", () => {
    render(useMapSettings);
    expect(captured.query?.placeholderData).toEqual({ mapScope: "MINE_AND_FEED" });
  });

  it("조회 실패는 삼키지 않고 오류로 남김 (화면이 기본값으로 그린다고 안내할 수 있게)", async () => {
    http.get.mockRejectedValue(serverError);
    render(useMapSettings);
    const client = captured.client!;

    await expect(client.fetchQuery({ queryKey: key, queryFn: captured.query!.queryFn as () => Promise<MapSettings> })).rejects.toBe(serverError);
    expect(client.getQueryState(key)?.status).toBe("error");
    expect(client.getQueryData(key)).toBeUndefined();
  });
});

describe("useSaveMapSettings", () => {
  it("성공하면 저장된 값으로", async () => {
    captured.client!.setQueryData(key, { mapScope: "MINE_AND_FEED" });
    http.patch.mockResolvedValue({ mapScope: "ALL" });

    await save({ mapScope: "ALL" });

    expect(captured.client!.getQueryData(key)).toEqual({ mapScope: "ALL" });
  });

  it("실패하면 고르기 전 값으로 되돌림", async () => {
    captured.client!.setQueryData(key, { mapScope: "MINE_ONLY" });
    let fail!: (error: unknown) => void;
    http.patch.mockReturnValue(new Promise((_resolve, reject) => { fail = reject; }));

    const running = save({ mapScope: "ALL" });
    await vi.waitFor(() => expect(captured.client!.getQueryData(key)).toEqual({ mapScope: "ALL" }));
    fail(serverError);

    await expect(running).rejects.toBe(serverError);
    expect(captured.client!.getQueryData(key)).toEqual({ mapScope: "MINE_ONLY" });
  });

  it("설정을 불러오지 못한 상태에서 저장도 실패하면 저장하지 않은 값을 남기지 않음", async () => {
    http.patch.mockRejectedValue(serverError);

    await expect(save({ mapScope: "MINE_ONLY" })).rejects.toBe(serverError);

    expect(captured.client!.getQueryData(key)).toBeUndefined();
  });
});
