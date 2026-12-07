import { describe, expect, it, vi } from "vitest";
import { createExportGate, exportAuditCsv } from "./exportAuditCsv";
import { fetchAuditLogs, recordAuditLogExport } from "../_api/operationsApi";
import { http } from "@/shared/api/http";

vi.mock("@/shared/api/http", () => ({ http: { get: vi.fn(), post: vi.fn() } }));

const rows = [{ id: 1 }, { id: 2 }];

describe("감사 기록 CSV 다운로드 순서", () => {
  it("수집이 끝나면 기록한 뒤 파일을 만든다", async () => {
    const order: string[] = [];
    await exportAuditCsv({
      collect: async () => {
        order.push("collect");
        return { items: rows, truncated: false };
      },
      record: async (summary) => {
        order.push("record");
        expect(summary).toEqual({ rowCount: 2, truncated: false });
      },
      download: (items) => {
        order.push("download");
        expect(items).toEqual(rows);
      },
    });
    expect(order).toEqual(["collect", "record", "download"]);
  });

  it("수집이 실패하면 기록과 파일을 만들지 않는다", async () => {
    const record = vi.fn();
    const download = vi.fn();
    await expect(exportAuditCsv({
      collect: async () => {
        throw new Error("목록 실패");
      },
      record,
      download,
    })).rejects.toThrow("목록 실패");
    expect(record).not.toHaveBeenCalled();
    expect(download).not.toHaveBeenCalled();
  });

  it("기록이 실패하면 파일을 만들지 않는다", async () => {
    const download = vi.fn();
    await expect(exportAuditCsv({
      collect: async () => ({ items: rows, truncated: true }),
      record: async () => {
        throw new Error("기록 실패");
      },
      download,
    })).rejects.toThrow("기록 실패");
    expect(download).not.toHaveBeenCalled();
  });

  it("다운로드 한 번에는 기록을 한 번만 남긴다", async () => {
    const record = vi.fn();
    await exportAuditCsv({
      collect: async () => ({ items: rows, truncated: false }),
      record,
      download: () => undefined,
    });
    expect(record).toHaveBeenCalledTimes(1);
  });

  it("겹친 클릭은 앞 요청만 실행한다", async () => {
    const gate = createExportGate();
    let release: () => void = () => undefined;
    const started = vi.fn();
    const first = gate(async () => {
      started();
      await new Promise<void>((resolve) => {
        release = resolve;
      });
    });
    const second = gate(async () => {
      started();
    });
    await Promise.resolve();
    expect(started).toHaveBeenCalledTimes(1);
    release();
    await first;
    await second;
    expect(started).toHaveBeenCalledTimes(1);
  });
});

describe("감사 기록 목록과 다운로드 기록", () => {
  it("목록 조회는 다운로드 기록을 만들지 않는다", async () => {
    vi.mocked(http.get).mockResolvedValue({ items: [], hasNext: false });
    await fetchAuditLogs({ action: "", adminUsername: "", from: "", to: "" }, 0);
    expect(http.post).not.toHaveBeenCalled();
  });

  it("기록 요청에는 관리자 식별자를 넣지 않는다", async () => {
    vi.mocked(http.post).mockResolvedValue(undefined);
    await recordAuditLogExport({ action: "HIDE_CONTENT", adminUsername: "ops", from: "2026-12-01", to: "" }, { rowCount: 2, truncated: false });
    expect(http.post).toHaveBeenCalledWith("/admin/audit-logs/export", {
      action: "HIDE_CONTENT",
      adminUsername: "ops",
      from: "2026-12-01",
      to: null,
      rowCount: 2,
      truncated: false,
    }, { expectedStatus: 204 });
  });
});
