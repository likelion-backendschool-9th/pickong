import { ALL_CATEGORIES } from "@/entities/place";
import type { SubmitPlaceInput } from "@/entities/place-submission";
import { ApiError } from "@/shared/api/errors";
import { isUuid } from "@/shared/lib/uuid";

export type SubmissionFields = { name: string; category: string; description: string };
type FieldErrors = Partial<Record<keyof SubmissionFields, string>>;

// 서버의 Java String.strip()과 같은 공백을 제거합니다. 줄바꿈 없는 공백(NBSP) 등은 남깁니다.
function strip(value: string) {
  return value.replace(/^[\u0009-\u000d\u001c-\u0020\u1680\u2000-\u2006\u2008-\u200a\u2028\u2029\u205f\u3000]+|[\u0009-\u000d\u001c-\u0020\u1680\u2000-\u2006\u2008-\u200a\u2028\u2029\u205f\u3000]+$/g, "");
}

export function validateSubmission(sourcePlaceId: string, fields: SubmissionFields):
  { input: SubmitPlaceInput; errors?: never } | { input?: never; errors: FieldErrors; invalidSource: boolean } {
  const name = strip(fields.name);
  const category = ALL_CATEGORIES.find((value) => fields.category === value);
  const description = strip(fields.description);
  const errors: FieldErrors = {};
  if (!name) errors.name = "장소 이름을 입력해 주세요.";
  else if ([...name].length > 40) errors.name = "장소 이름은 40자까지 입력할 수 있어요.";
  if (!category) errors.category = fields.category ? "카테고리를 다시 선택해 주세요." : "카테고리를 선택해 주세요.";
  if ([...description].length > 200) errors.description = "설명은 200자까지 입력할 수 있어요.";

  const invalidSource = !isUuid(sourcePlaceId);
  if (invalidSource || errors.name || !category || errors.description) return { errors, invalidSource };
  return { input: { sourcePlaceId, name, category, description: description || null } };
}

export function submissionFieldErrors(error: unknown): FieldErrors {
  if (!(error instanceof ApiError)) return {};
  switch (error.code) {
    case "SUBMISSION_NAME_REQUIRED":
    case "NAME_TOO_LONG":
      return { name: error.message };
    case "CATEGORY_REQUIRED":
    case "INVALID_CATEGORY":
      return { category: error.message };
    case "DESCRIPTION_TOO_LONG":
      return { description: error.message };
    default:
      return {};
  }
}
