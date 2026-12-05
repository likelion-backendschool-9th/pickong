import { http } from "@/shared/api/http";
import type { AdminPlaceDetailDto, AdminPlaceSummaryDto } from "./dto";
import { toAdminPlaceCreateRequest, toAdminPlaceDetail, toAdminPlaceSummary, toAdminPlaceUpdateRequest } from "./mapper";
import type { AdminPlaceCreateInput, AdminPlaceUpdateInput } from "../_lib/models";

/**
 * 관리자 장소 API. 회원 /places, 제보 /admin/place-submissions와 다른 경로입니다.
 * 개발 Mock과 백엔드는 동일한 장소 요청 계약을 사용합니다.
 */
function placePath(id: string) {
  return `/admin/places/${encodeURIComponent(id)}`;
}

export const adminPlaceApi = {
  list: async (signal?: AbortSignal) => (await http.get<AdminPlaceSummaryDto[]>("/admin/places", { signal })).map(toAdminPlaceSummary),
  detail: async (id: string, signal?: AbortSignal) => toAdminPlaceDetail(await http.get<AdminPlaceDetailDto>(placePath(id), { signal })),
  create: async (input: AdminPlaceCreateInput) =>
    toAdminPlaceDetail(await http.post<AdminPlaceDetailDto>("/admin/places", toAdminPlaceCreateRequest(input))),
  update: async (id: string, input: AdminPlaceUpdateInput) =>
    toAdminPlaceDetail(await http.patch<AdminPlaceDetailDto>(placePath(id), toAdminPlaceUpdateRequest(input))),
  remove: (id: string) => http.delete<void>(placePath(id)),
};
