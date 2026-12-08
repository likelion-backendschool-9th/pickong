import { describe, expect, it } from "vitest";
import type { ImportJob } from "../_api/mapper";
import { afterFailure, afterPollingError, progressPercent, reusableSaveResult, saveSource, stepState } from "./importJob";

const job = (over: Partial<ImportJob>): ImportJob => ({
  id: "1",
  source: { type: "URL", value: "https://blog.naver.com/a/1" },
  status: "FAILED",
  step: 1,
  totalSteps: 4,
  failureCode: null,
  failureReason: null,
  candidates: [],
  ...over,
});

describe("afterFailure", () => {
  it("링크를 읽지 못했으면 텍스트 입력으로, 서버 문구 그대로", () => {
    expect(afterFailure(job({ failureCode: "SOURCE_NOT_FOUND", failureReason: "글을 열 수 없어요." }))).toEqual({
      mode: "text",
      message: "글을 열 수 없어요.",
    });
    expect(afterFailure(job({ failureCode: "CONTENT_EMPTY" })).mode).toBe("text");
  });

  it("분석 실패는 링크 입력으로 돌아가 다시 시도", () => {
    expect(afterFailure(job({ failureCode: "EXTRACTION_FAILED", failureReason: "장소를 분석하지 못했어요." }))).toEqual({
      mode: "url",
      message: "장소를 분석하지 못했어요.",
    });
  });

  it("텍스트로 시작했으면 실패해도 텍스트 입력, 문구가 없으면 기본 문구", () => {
    const result = afterFailure(job({ source: { type: "TEXT", value: "본문" }, failureCode: "TIMEOUT" }));
    expect(result.mode).toBe("text");
    expect(result.message).toContain("다시 시도");
  });
});

describe("stepState · progressPercent", () => {
  it("step은 지금 진행 중인 단계(1부터), 시작 전 0은 첫 단계 진행 중으로", () => {
    expect([0, 1, 2, 3].map((i) => stepState(0, i))).toEqual(["active", "todo", "todo", "todo"]);
    expect([0, 1, 2, 3].map((i) => stepState(3, i))).toEqual(["done", "done", "active", "todo"]);
    expect(progressPercent(0, 4)).toBe(0);
    expect(progressPercent(3, 4)).toBe(50);
    expect(progressPercent(4, 4)).toBe(75);
  });
});

describe("afterPollingError", () => {
  it("시작한 입력 방식으로 돌아가고 불러오지 못했다고 안내", () => {
    expect(afterPollingError(job({}))).toEqual({ mode: "url", message: "분석 결과를 불러오지 못했어요. 잠시 후 다시 시도해 주세요." });
    expect(afterPollingError(job({ source: { type: "TEXT", value: "본문" } })).mode).toBe("text");
    expect(afterPollingError(null).mode).toBe("url");
  });
});

describe("saveSource", () => {
  it("링크면 원문 URL을 출처로, 텍스트면 출처 주소 없음", () => {
    expect(saveSource(job({}))).toEqual({
      type: "LINK_IMPORT",
      refId: "https://blog.naver.com/a/1",
      label: "링크에서 가져옴",
    });
    expect(saveSource(job({ source: { type: "TEXT", value: "본문" } })).refId).toBeNull();
    expect(saveSource(null).refId).toBeNull();
  });
});

describe("reusableSaveResult (#548)", () => {
  const saved = { placeIds: ["a", "b"], result: "저장 결과" };

  it("저장한 적이 없으면 새로 저장한다", () => {
    expect(reusableSaveResult(null, ["a"])).toBeNull();
  });

  it("같은 장소를 다시 저장하려 하면(순서 무관) 앞의 결과를 다시 쓴다", () => {
    expect(reusableSaveResult(saved, ["b", "a"])).toBe("저장 결과");
  });

  it("이전 단계에서 장소를 더 고르거나 뺐으면 새로 저장한다", () => {
    expect(reusableSaveResult(saved, ["a", "b", "c"])).toBeNull();
    expect(reusableSaveResult(saved, ["a"])).toBeNull();
  });

  it("다른 링크를 가져와 장소가 바뀌었으면 새로 저장한다", () => {
    expect(reusableSaveResult(saved, ["c", "d"])).toBeNull();
  });
});
