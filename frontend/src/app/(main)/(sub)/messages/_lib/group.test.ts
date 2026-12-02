import { describe, expect, it } from "vitest";
import { createButton, normalizeUsername, pickError, remainingSeats } from "./group";

describe("normalizeUsername", () => {
  it("앞뒤 공백 · 맨 앞 @를 지우고 소문자로", () => {
    expect(normalizeUsername("  @JiMin ")).toBe("jimin");
    expect(normalizeUsername("minsu")).toBe("minsu");
  });
});

describe("pickError", () => {
  it("나 · 이미 참여 중 · 이미 고른 사람을 구분해서 알려 준다 (대소문자 무시)", () => {
    expect(pickError("", { picked: [] }, 5)).toBe("아이디를 입력해 주세요.");
    expect(pickError("tmdwh", { me: "TmDwh", picked: [] }, 5)).toBe("나 자신은 추가할 수 없어요.");
    expect(pickError("jimin", { members: ["jimin"], picked: [] }, 5)).toBe("이미 참여 중인 사람이에요.");
    expect(pickError("jimin", { picked: ["jimin"] }, 5)).toBe("이미 추가한 사람이에요.");
  });

  it("자리가 없으면 안 되고, 1:1 대화를 한 사람인지와는 관계없이 추가할 수 있다", () => {
    expect(pickError("haeun", { picked: [] }, 0)).toBe("그룹 채팅은 10명까지 참여할 수 있어요.");
    expect(pickError("haeun", { me: "seungjo", picked: ["jimin"] }, 1)).toBeNull();
  });
});

describe("createButton", () => {
  it("이름이 없으면 이름부터, 그다음 인원을 알려 준다", () => {
    expect(createButton("  ", 2)).toEqual({ ready: false, label: "채팅방 이름을 입력해 주세요" });
    expect(createButton("가".repeat(21), 2)).toEqual({ ready: false, label: "채팅방 이름을 20자 이하로 줄여 주세요" });
    expect(createButton("모임", 1)).toEqual({ ready: false, label: "1명 더 초대해 주세요" });
    expect(createButton("모임", 0)).toEqual({ ready: false, label: "2명 더 초대해 주세요" });
    expect(createButton("모임", 2)).toEqual({ ready: true, label: "2명과 채팅방 만들기" });
  });
});

describe("remainingSeats", () => {
  it("나 포함 10명까지", () => {
    expect(remainingSeats(1)).toBe(9);
    expect(remainingSeats(10)).toBe(0);
    expect(remainingSeats(12)).toBe(0);
  });
});
