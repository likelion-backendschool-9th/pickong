import type { SavedPlace } from "@/entities/place";
import { isUuid } from "@/shared/lib/uuid";

/**
 * 지도 카드에 보일 장소 제보 안내 (#517, #519).
 * - submit: 제보할 수 있고 이력이 없음 → 제보 링크
 * - resubmit: 가장 최근 제보가 반려돼 다시 제보할 수 있음 → 다시 제보 링크
 * - pending: 검토 중 (링크 없음)
 * - approved: 공개 지도에 등록됨 (링크 없음)
 * - null: 안내 없음 (공개 지도 장소, 남의 장소 등)
 */
export type SubmissionHint = "submit" | "resubmit" | "pending" | "approved";

type HintSource = Pick<SavedPlace, "canSubmitPlace" | "submissionStatus"> & { place: Pick<SavedPlace["place"], "id"> };

export function submissionHint(saved: HintSource): SubmissionHint | null {
  // 제보 화면 주소는 원본 장소의 공개 UUID라, UUID가 아니면 링크를 만들지 않습니다
  if (saved.canSubmitPlace && isUuid(saved.place.id)) {
    return saved.submissionStatus === "REJECTED" ? "resubmit" : "submit";
  }
  if (saved.submissionStatus === "PENDING") return "pending";
  if (saved.submissionStatus === "APPROVED") return "approved";
  return null;
}
