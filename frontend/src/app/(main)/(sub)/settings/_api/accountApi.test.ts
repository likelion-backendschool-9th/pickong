import { createElement } from "react";
import { renderToStaticMarkup } from "react-dom/server";
import { QueryClient, type MutationOptions } from "@tanstack/react-query";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { ApiError } from "@/shared/api/errors";
import { useSaveNotificationSettings, type NotificationSettings } from "./accountApi";

type Context = { previous?: NotificationSettings };

const captured = vi.hoisted(() => ({
  client: null as QueryClient | null,
  mutation: null as MutationOptions<NotificationSettings, Error, NotificationSettings, Context> | null,
}));
const http = vi.hoisted(() => ({ get: vi.fn(), put: vi.fn() }));

vi.mock("@/shared/api/http", () => ({ http }));
vi.mock("@tanstack/react-query", async (load) => {
  const original = await load<typeof import("@tanstack/react-query")>();
  return {
    ...original,
    useQueryClient: () => captured.client,
    useMutation: (options: typeof captured.mutation) => {
      captured.mutation = options;
      return {};
    },
  };
});

const key = ["me", "notification-settings"];
const serverError = new ApiError(500, "INTERNAL_ERROR", "잠시 후 다시 시도해 주세요.");

const base: NotificationSettings = {
  pushEnabled: true,
  items: { like: true, comment: true, follow: true, message: true, planReminder: true },
  planReminderTime: { day: "DAY_BEFORE", hour: 20 },
};

/** 요청을 시작만 하고(응답 전) 결과 Promise를 돌려줌 */
function save(settings: NotificationSettings) {
  function Probe() {
    useSaveNotificationSettings();
    return null;
  }
  renderToStaticMarkup(createElement(Probe));
  const client = captured.client!;
  return client.getMutationCache().build(client, captured.mutation!).execute(settings);
}

function deferred<T>() {
  let resolve!: (value: T) => void;
  const promise = new Promise<T>((r) => (resolve = r));
  return { promise, resolve };
}

const cached = () => captured.client!.getQueryData<NotificationSettings>(key);

beforeEach(() => {
  captured.client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  captured.client.setQueryData(key, base);
  http.put.mockReset();
});
afterEach(() => captured.client?.clear());

describe("useSaveNotificationSettings", () => {
  it("응답 전에 캐시를 먼저 바꿔, 이어서 바꾸는 값이 앞의 변경을 덮지 않음", async () => {
    const first = deferred<NotificationSettings>();
    const second = deferred<NotificationSettings>();
    http.put.mockReturnValueOnce(first.promise).mockReturnValueOnce(second.promise);

    const day = { ...base, planReminderTime: { day: "SAME_DAY" as const, hour: 20 } };
    const a = save(day);
    await vi.waitFor(() => expect(cached()).toEqual(day));

    // 화면은 지금 캐시에 다음 변경을 더해 보냄
    const both = { ...cached()!, planReminderTime: { ...cached()!.planReminderTime, hour: 8 } };
    const b = save(both);
    await vi.waitFor(() => expect(http.put).toHaveBeenCalledTimes(2));
    expect(http.put.mock.calls[1][1].planReminderTime).toEqual({ day: "SAME_DAY", hour: 8 });

    // 앞 요청의 응답이 늦게 와도 뒤의 변경을 덮지 않음
    first.resolve(day);
    await a;
    expect(cached()).toEqual(both);

    second.resolve(both);
    await b;
    expect(cached()).toEqual(both);
  });

  it("마지막 요청이면 서버가 돌려준 값으로 맞춤", async () => {
    const next = { ...base, pushEnabled: false };
    http.put.mockResolvedValue({ ...next, items: { ...next.items, like: false } });

    await save(next);

    expect(cached()?.items.like).toBe(false);
  });

  it("실패하면 바꾸기 전 값으로 되돌림", async () => {
    http.put.mockRejectedValue(serverError);

    await expect(save({ ...base, pushEnabled: false })).rejects.toBe(serverError);

    expect(cached()).toEqual(base);
  });
});
