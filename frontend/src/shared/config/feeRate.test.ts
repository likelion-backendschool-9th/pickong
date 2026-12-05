import { readFileSync } from "node:fs";
import { describe, expect, it } from "vitest";
import { CREATOR_FEE_PERCENT, CREATOR_FEE_RATE } from "./feeRate";

describe("크리에이터 수수료율", () => {
  it("화면 문구와 mock이 같은 값을 쓴다", () => {
    // 화면 코드와 mock은 서로 import하지 않아 파일 내용으로 비교
    const mock = readFileSync(new URL("../../../mocks/feeRate.ts", import.meta.url), "utf8");
    expect(Number(mock.match(/CREATOR_FEE_RATE = ([\d.]+)/)?.[1])).toBe(CREATOR_FEE_RATE);
    expect(CREATOR_FEE_PERCENT).toBe(30);
  });
});
