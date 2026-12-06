import { describe, expect, it } from "vitest";
import { claimSubmit } from "@/shared/lib/claimSubmit";
import { accountDigits, accountNumberError, applyPayload, channelUrlError, creatorHistoryRows, introError, netAmount, normalizeChannelUrl, planError, trimEdges } from "./creator";

describe("크리에이터 신청 검증", () => {
  it("같은 차례의 두 번째 제출은 요청을 만들지 않는다", () => {
    const inFlight = { current: false };
    expect(claimSubmit(inFlight, true)).toBe(true);
    expect(claimSubmit(inFlight, true)).toBe(false);
    inFlight.current = false;
    expect(claimSubmit(inFlight, false)).toBe(false);
  });

  it("소개는 공백을 빼고 UTF-16 길이 10자 이상", () => {
    expect(introError("   짧아요   ")).not.toBeNull();
    expect(introError("성수 카페를 3년째 다니고 있어요")).toBeNull();
    expect(introError(`\u00a0${"가".repeat(10)}\u3000`)).toBeNull();
    expect(introError("🙂".repeat(5))).toBeNull();
    expect(introError("🙂".repeat(4))).not.toBeNull();
  });

  it("채널 주소는 비워 두거나 http(s) 절대 주소", () => {
    expect(channelUrlError("")).toBeNull();
    expect(normalizeChannelUrl(" \u00a0")).toBeNull();
    expect(channelUrlError("instagram.com/me")).not.toBeNull();
    expect(channelUrlError("ftp://example.com/channel")).not.toBeNull();
    expect(channelUrlError("https://instagram.com/me")).toBeNull();
    expect(normalizeChannelUrl("\thttps://example.com/a\u00a0")).toBe("https://example.com/a");
    expect(trimEdges("\u0085계획\u3000")).toBe("계획");
    expect(planError("  ")).not.toBeNull();
    expect(planError("성수 카페 지도")).toBeNull();
  });

  it("신청 본문은 회원 ID 없이 채널만 null로 보낼 수 있다", () => {
    expect(applyPayload({ category: "CAFE", channelUrl: "  ", intro: "성수 카페를 소개합니다", plan: " 숨은 카페 " })).toEqual({
      category: "CAFE", channelUrl: null, intro: "성수 카페를 소개합니다", plan: "숨은 카페",
    });
    expect(applyPayload({ category: "FOOD", channelUrl: "ftp://example.com", intro: "맛집을 오래 기록했어요", plan: "점심" })).toBeNull();
    expect(applyPayload({ category: null, channelUrl: "", intro: "맛집을 오래 기록했어요", plan: "점심" })).toBeNull();
    const sent = applyPayload({ category: "ETC", channelUrl: "https://example.com/a", intro: "열 글자를 넘기는 소개", plan: "계획" });
    expect(sent && "userId" in sent).toBe(false);
  });

  it("대기·반려의 최신 회차는 이력 목록에서 한 번만 나온다", () => {
    const current = { id: "new" };
    const older = { id: "old" };
    expect(creatorHistoryRows({ status: "PENDING", application: current, history: [current, older] }).map((row) => row.id)).toEqual(["old"]);
    expect(creatorHistoryRows({ status: "REJECTED", application: current, history: [current, older] }).map((row) => row.id)).toEqual(["old"]);
    expect(creatorHistoryRows({ status: "APPROVED", application: current, history: [current, older] }).map((row) => row.id)).toEqual(["new", "old"]);
    expect(creatorHistoryRows({ status: "SUSPENDED", application: null, history: [older] }).map((row) => row.id)).toEqual(["old"]);
    expect(creatorHistoryRows({ status: "NONE", application: null, history: [] })).toEqual([]);
  });
});

describe("정산 계좌", () => {
  it("숫자만 남기고 14자리에서 자른다", () => {
    expect(accountDigits("123-456-789012-345")).toBe("12345678901234");
  });

  it("10~14자리만 통과", () => {
    expect(accountNumberError("")).toBe("계좌번호를 입력해 주세요.");
    expect(accountNumberError("123-456")).not.toBeNull();
    expect(accountNumberError("123-456-7890")).toBeNull();
  });
});

describe("netAmount", () => {
  it("수수료(반올림)를 뺀 금액", () => {
    expect(netAmount(1900, 0.2)).toBe(1520);
    expect(netAmount(999, 0.2)).toBe(799);
  });
});
