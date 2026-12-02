export type ReportTargetType = "POST" | "COMMENT" | "USER" | "COLLECTION";

/** 두 줄을 넘거나 한 줄이 길면 카드 안에서 펼칩니다. */
export function reportBodyNeedsToggle(text: string): boolean {
  return text.split("\n").length > 2 || text.length > 80;
}

export function reportChangeLabel(targetType: ReportTargetType): string {
  return targetType === "POST" || targetType === "COMMENT" ? "본문 변경 감지" : "내용 변경 감지";
}
