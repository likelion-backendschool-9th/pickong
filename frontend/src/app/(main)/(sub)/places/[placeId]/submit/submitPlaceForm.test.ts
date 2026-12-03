import { describe, expect, it } from "vitest";
import { ApiError } from "@/shared/api/errors";
import { submissionFieldErrors, validateSubmission } from "./submitPlaceForm";

const sourcePlaceId = "56e143a4-d870-43de-ba9e-14c291196334";
const fields = { name: "서울숲", category: "PARK", description: "" };

describe("validateSubmission", () => {
  it("UUID가 잘못되면 요청을 만들지 않는다", () => {
    expect(validateSubmission("7", fields)).toMatchObject({ invalidSource: true });
    expect(validateSubmission("1-1-1-1-1", fields).input).toBeUndefined();
  });

  it.each(["", "  \u3000\t"])("빈 이름 %j를 거절한다", (name) => {
    expect(validateSubmission(sourcePlaceId, { ...fields, name }).errors?.name).toBeTruthy();
  });

  it("이모지 40자와 설명 200자를 허용하고 양쪽 공백을 자른다", () => {
    const name = "😀".repeat(40);
    const description = "𠮷".repeat(200);
    expect(validateSubmission(sourcePlaceId, { ...fields, name: " " + name, description: description + " " }).input)
      .toEqual({ sourcePlaceId, name, category: "PARK", description });
  });

  it("이름 41자와 설명 201자를 거절한다", () => {
    const result = validateSubmission(sourcePlaceId, { ...fields, name: "😀".repeat(41), description: "𠮷".repeat(201) });
    expect(result.input).toBeUndefined();
    expect(result.errors).toEqual({ name: expect.any(String), description: expect.any(String) });
  });

  it.each(["", "UNKNOWN"])("카테고리 %j를 거절한다", (category) => {
    expect(validateSubmission(sourcePlaceId, { ...fields, category }).errors?.category).toBeTruthy();
  });

  it.each(["", "  \u3000\t"])("비어 있는 설명 %j를 null로 보낸다", (description) => {
    expect(validateSubmission(sourcePlaceId, { ...fields, description }).input?.description).toBeNull();
  });

  it("서버와 같은 방식으로 NBSP는 설명에 보존한다", () => {
    expect(validateSubmission(sourcePlaceId, { ...fields, description: "\u00a0" }).input?.description).toBe("\u00a0");
  });
});

describe("submissionFieldErrors", () => {
  it.each([
    ["SUBMISSION_NAME_REQUIRED", "name"], ["NAME_TOO_LONG", "name"], ["CATEGORY_REQUIRED", "category"],
    ["INVALID_CATEGORY", "category"], ["DESCRIPTION_TOO_LONG", "description"],
  ])("오류 %s를 %s 필드에 표시한다", (code, field) => {
    expect(submissionFieldErrors(new ApiError(400, code, "안내"))).toEqual({ [field]: "안내" });
  });

  it("원본 좌표 오류는 폼 전체에 안내하도록 필드 오류를 만들지 않는다", () => {
    expect(submissionFieldErrors(new ApiError(400, "INVALID_COORDINATES", "안내"))).toEqual({});
  });
});
