import { QueryClient } from "@tanstack/react-query";
import { describe, expect, it, vi } from "vitest";
import { notificationKeys } from "./keys";

// 실제 연결 없이 이벤트 → 캐시 반영만 확인합니다.
vi.mock("@/shared/realtime/connection", () => ({ realtime: {} }));

const { handleNotificationEvent } = await import("./realtime");

describe("알림 실시간 이벤트", () => {
  it("새 알림 소식이면 안 읽은 수 · 목록을 다시 불러오게 한다", () => {
    const qc = new QueryClient();
    qc.setQueryData(notificationKeys.unread(), 1);
    qc.setQueryData(notificationKeys.list(), { pages: [], pageParams: [] });
    handleNotificationEvent(qc, { type: "NOTIFICATION_CREATED" });
    expect(qc.getQueryState(notificationKeys.unread())?.isInvalidated).toBe(true);
    expect(qc.getQueryState(notificationKeys.list())?.isInvalidated).toBe(true);
  });

  it("모르는 소식은 무시한다", () => {
    const qc = new QueryClient();
    qc.setQueryData(notificationKeys.unread(), 1);
    handleNotificationEvent(qc, { type: "SOMETHING_ELSE" });
    handleNotificationEvent(qc, null);
    expect(qc.getQueryState(notificationKeys.unread())?.isInvalidated).toBe(false);
  });
});
