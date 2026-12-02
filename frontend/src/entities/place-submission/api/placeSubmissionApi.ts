import { ApiError } from "@/shared/api/errors";
import { http } from "@/shared/api/http";
import type { SubmitPlaceInput } from "../model";
import type { PlaceSubmissionDto } from "./dto";
import { toPlaceSubmission } from "./mapper";

/** 장소 제보. 화면은 이 함수만 호출하고, mock과 실제 API는 같은 경로를 씁니다. */
export const placeSubmissionApi = {
  /** 사용자 제보. 승인 전에는 공개 장소 목록에 들어가지 않습니다. */
  submit: async ({ sourcePlaceId, name, category, description }: SubmitPlaceInput) => {
    const dto = await http.post<PlaceSubmissionDto>("/place-submissions", { sourcePlaceId, name, category, description },
      { expectedStatus: 201 });
    if (!dto?.id || dto.status !== "PENDING" || dto.placeId !== null || dto.reviewedAt !== null ||
        dto.rejectReason !== null || dto.imageUrl !== null) {
      throw new ApiError(201, "INVALID_SUBMISSION_RESPONSE", "접수 결과를 확인할 수 없어요. 잠시 후 다시 시도해 주세요.");
    }
    return toPlaceSubmission(dto);
  },
  list: async () => (await http.get<PlaceSubmissionDto[]>("/admin/place-submissions")).map(toPlaceSubmission),
  detail: async (id: string) => toPlaceSubmission(await http.get<PlaceSubmissionDto>(`/admin/place-submissions/${id}`)),
  approve: async (id: string) => toPlaceSubmission(await http.post<PlaceSubmissionDto>(`/admin/place-submissions/${id}/approve`)),
  reject: async (id: string, reason: string) =>
    toPlaceSubmission(await http.post<PlaceSubmissionDto>(`/admin/place-submissions/${id}/reject`, { reason })),
};
