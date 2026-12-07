import { describe, expect, it } from "vitest";
import { countByStatus, passwordError, usernameError } from "./accountForm";

describe("관리자 계정 입력 규칙 (#502)", () => {
  it("아이디는 영문 소문자로 시작하는 4~30자", () => {
    expect(usernameError(" ops.kim-01 ")).toBeNull();
    expect(usernameError("")).toContain("입력");
    expect(usernameError("abc")).not.toBeNull();
    expect(usernameError("Staff01")).not.toBeNull();
    expect(usernameError("1staff")).not.toBeNull();
    expect(usernameError("a".repeat(31))).not.toBeNull();
  });

  it("비밀번호는 8자 이상 72바이트 이하에 영문과 숫자를 함께", () => {
    expect(passwordError("abcd1234")).toBeNull();
    expect(passwordError("abc1234")).toContain("8자");
    expect(passwordError("abcdefgh")).toContain("영문과 숫자");
    expect(passwordError("12345678")).toContain("영문과 숫자");
    expect(passwordError(`a1${"가".repeat(24)}`)).toContain("72바이트");
  });

  it("상태별로 센다", () => {
    expect(countByStatus([{ status: "ACTIVE" }, { status: "ACTIVE" }, { status: "DELETED" }])).toEqual({ ACTIVE: 2, DISABLED: 0, DELETED: 1 });
  });
});
