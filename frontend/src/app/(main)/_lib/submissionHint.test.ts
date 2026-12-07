import { describe, expect, it } from "vitest";
import { submissionHint } from "./submissionHint";

const UUID = "4f1c2a9e-7b3d-4c5e-9a1f-2b3c4d5e6f70";
const hint = (canSubmitPlace: boolean, submissionStatus: "PENDING" | "APPROVED" | "REJECTED" | null, id = UUID) =>
  submissionHint({ canSubmitPlace, submissionStatus, place: { id } });

describe("submissionHint", () => {
  it("제보할 수 있고 이력이 없으면 제보 링크", () => {
    expect(hint(true, null)).toBe("submit");
  });

  it("가장 최근 제보가 반려됐으면 다시 제보 링크", () => {
    expect(hint(true, "REJECTED")).toBe("resubmit");
  });

  it("검토 중 · 승인된 제보는 링크 없이 상태만", () => {
    expect(hint(false, "PENDING")).toBe("pending");
    expect(hint(false, "APPROVED")).toBe("approved");
  });

  it("제보할 수 없고 이력도 없으면 안내 없음", () => {
    expect(hint(false, null)).toBeNull();
  });

  it("반려됐어도 서버가 제보 불가로 보면 링크를 만들지 않음", () => {
    expect(hint(false, "REJECTED")).toBeNull();
  });

  it("장소 id가 UUID가 아니면 제보 링크를 만들지 않음", () => {
    expect(hint(true, null, "p-1")).toBeNull();
    expect(hint(true, "REJECTED", "p-1")).toBeNull();
  });
});
