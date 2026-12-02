import type { PlaceDto } from "@/entities/place";

/** common_blueprint 5.18 ImportCandidateDto */
export interface ImportCandidateDto {
  tempId: string;
  extractedName: string;
  /** 본문의 주소를 정리한 값. 없으면 동네 이름, 그것도 없으면 null */
  extractedAddress: string | null;
  /** 장소를 언급한 본문 문장 */
  evidence: string | null;
  /** 확인이 필요하면 null (비슷한 장소는 alternatives) */
  matchedPlace: PlaceDto | null;
  alternatives: PlaceDto[];
  confidence: number;
  needsReview: boolean;
  duplicateOf: string | null;
  alreadySaved: boolean;
  /** 우리 DB에 없는 장소의 주소를 좌표로 바꾼 위치(건물 기준, 행정안전부 API). 못 바꿨으면 null */
  geocodedLocation: { lat: number; lng: number; roadAddress: string } | null;
}

/** common_blueprint 5.18 ImportJobDto */
export interface ImportJobDto {
  id: string;
  /** TEXT면 value는 앞 100자 */
  source: { type: "URL" | "TEXT"; value: string };
  status: "RUNNING" | "DONE" | "FAILED" | "CANCELED";
  /** 지금 진행 중인 단계 (1 수집 · 2 추출 · 3 매칭 · 4 마무리). 시작 전 0 */
  step: number;
  totalSteps: number;
  failureCode: string | null;
  failureReason: string | null;
  candidates: ImportCandidateDto[];
}
