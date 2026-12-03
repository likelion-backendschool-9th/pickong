import { toPlace, type Place } from "@/entities/place";
import type { LatLng } from "@/shared/map";
import type { ImportCandidateDto, ImportJobDto } from "./dto";

/** 링크에서 추출한 장소 후보 (이 페이지에서만 사용하므로 entities가 아닌 페이지 옆에 둡니다) */
export interface ImportCandidate {
  tempId: string;
  extractedName: string;
  /** 본문에서 정리한 주소 또는 동네 이름. 없으면 빈 문자열 */
  extractedAddress: string;
  evidence: string | null;
  /** 자동으로 확인된 장소. 확인이 필요하면 null */
  matchedPlace: Place | null;
  /** 고를 수 있는 비슷한 장소 (가장 비슷한 곳이 맨 앞) */
  alternatives: Place[];
  confidence: number;
  /** 위치가 불명확해서 사용자 확인이 필요한 후보. 자동으로 선택·저장하지 않습니다. */
  needsReview: boolean;
  /** 같은 링크 안에서 중복으로 언급된 후보 → 목록에서 제외 */
  duplicateOf: string | null;
  /** 이미 내 지도에 있는 장소 → 새로 만들지 않고 컬렉션에만 연결 */
  alreadySaved: boolean;
  /**
   * 우리 DB에 없는 장소의 주소로 찾은 위치. 건물 기준이라 실제 매장과 조금 다를 수 있어,
   * 사용자가 지도에서 확인한 뒤에만 내 장소로 등록합니다. 못 찾았으면 null
   */
  geocodedLocation: { location: LatLng; roadAddress: string } | null;
}

export interface ImportJob {
  id: string;
  source: { type: "URL" | "TEXT"; value: string };
  status: "RUNNING" | "DONE" | "FAILED" | "CANCELED";
  /** 지금 진행 중인 단계 (1부터). 시작 전 0 */
  step: number;
  totalSteps: number;
  failureCode: string | null;
  failureReason: string | null;
  candidates: ImportCandidate[];
}

const toCandidate = (dto: ImportCandidateDto): ImportCandidate => ({
  ...dto,
  extractedAddress: dto.extractedAddress ?? "",
  matchedPlace: dto.matchedPlace ? toPlace(dto.matchedPlace) : null,
  alternatives: dto.alternatives.map(toPlace),
  geocodedLocation: dto.geocodedLocation
    ? { location: { lat: dto.geocodedLocation.lat, lng: dto.geocodedLocation.lng }, roadAddress: dto.geocodedLocation.roadAddress }
    : null,
});

export const toImportJob = (dto: ImportJobDto): ImportJob => ({ ...dto, candidates: dto.candidates.map(toCandidate) });
