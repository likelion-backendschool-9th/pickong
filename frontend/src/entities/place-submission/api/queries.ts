import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { placeKeys, type PlaceDetail, type SavedPlace } from "@/entities/place";
import { ApiError } from "@/shared/api/errors";
import { placeSubmissionApi } from "./placeSubmissionApi";

export const placeSubmissionKeys = {
  all: ["place-submissions"] as const,
  list: () => [...placeSubmissionKeys.all, "list"] as const,
  detail: (id: string) => [...placeSubmissionKeys.all, "detail", id] as const,
};

export const usePlaceSubmissions = () =>
  useQuery({ queryKey: placeSubmissionKeys.list(), queryFn: placeSubmissionApi.list });

export const usePlaceSubmission = (id: string) =>
  useQuery({ queryKey: placeSubmissionKeys.detail(id), queryFn: () => placeSubmissionApi.detail(id) });

function useSyncSubmission() {
  const qc = useQueryClient();
  return (id: string) => {
    qc.invalidateQueries({ queryKey: placeSubmissionKeys.detail(id) });
    qc.invalidateQueries({ queryKey: placeSubmissionKeys.list() });
  };
}

export function useApprovePlaceSubmission() {
  const sync = useSyncSubmission();
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (id: string) => placeSubmissionApi.approve(id),
    onSuccess: (submission) => {
      qc.setQueryData(placeSubmissionKeys.detail(submission.id), submission);
      sync(submission.id);
      qc.invalidateQueries({ queryKey: placeKeys.all });
    },
  });
}

/** 제보만 만들고 공개 장소 캐시는 건드리지 않습니다. 승인 후에야 지도 데이터가 바뀝니다. */
export function useSubmitPlace() {
  const qc = useQueryClient();
  /** accepted: 방금 접수됐으면 목록을 다시 받기 전에도 '검토 중'으로 보이게 합니다 (#519) */
  const refreshEligibility = (sourcePlaceId: string, accepted = false) => {
    const queryKey = placeKeys.saved();
    const patch = (row: SavedPlace): SavedPlace =>
      ({ ...row, canSubmitPlace: false, ...(accepted && { submissionStatus: "PENDING" as const, submissionRejectReason: null }) });
    qc.setQueryData<SavedPlace[]>(queryKey, (saved) => saved?.map((row) =>
      row.place.id.toLowerCase() === sourcePlaceId.toLowerCase() ? patch(row) : row));
    void qc.invalidateQueries({ queryKey, exact: true });
    // 장소 상세의 저장 기록에도 같은 값을 반영합니다 (#524)
    qc.setQueriesData<PlaceDetail>({ queryKey: placeKeys.details() }, (detail) =>
      detail?.saved && detail.saved.place.id.toLowerCase() === sourcePlaceId.toLowerCase()
        ? { ...detail, saved: patch(detail.saved) }
        : detail);
    void qc.invalidateQueries({ queryKey: placeKeys.details() });
  };
  return useMutation({
    mutationFn: placeSubmissionApi.submit,
    retry: false,
    onSuccess: (_, { sourcePlaceId }) => {
      refreshEligibility(sourcePlaceId, true);
      void qc.invalidateQueries({ queryKey: placeSubmissionKeys.list() });
    },
    onError: (error, { sourcePlaceId }) => {
      if (error instanceof ApiError && (error.code === "PLACE_SUBMISSION_ALREADY_EXISTS" || error.code === "PLACE_NOT_FOUND")) {
        refreshEligibility(sourcePlaceId);
      }
    },
  });
}

export function useRejectPlaceSubmission() {
  const sync = useSyncSubmission();
  const qc = useQueryClient();
  return useMutation({
    mutationFn: ({ id, reason }: { id: string; reason: string }) => placeSubmissionApi.reject(id, reason),
    onSuccess: (submission) => {
      qc.setQueryData(placeSubmissionKeys.detail(submission.id), submission);
      sync(submission.id);
    },
  });
}
