import { useMutation, useQueryClient } from "@tanstack/react-query";
import { uploadPhoto } from "@/entities/media";
import { placeKeys, savedPlaceApi, type SavedPlace } from "@/entities/place";
import { prepareImage } from "@/shared/lib/image";
import { changeSavedPlacePhoto, type PhotoChangeDeps } from "./photoChange";

const deps: PhotoChangeDeps = {
  prepare: prepareImage,
  upload: async (file) => (await uploadPhoto(file, "SAVED_PLACE")).mediaId,
  addPhoto: savedPlaceApi.addPhoto,
  removePhoto: savedPlaceApi.removePhoto,
};

/** 사진이 바뀌면 저장 목록(내 지도 · 목록)과 장소 상세의 saved.photo를 다시 받습니다. 서명 주소도 새로 받습니다. */
function useInvalidatePhotos() {
  const qc = useQueryClient();
  return () => Promise.all([qc.invalidateQueries({ queryKey: placeKeys.saved() }), qc.invalidateQueries({ queryKey: placeKeys.details() })]);
}

/** 내 저장 장소 사진 올리기 · 바꾸기 (있으면 지운 뒤 새로 붙임, photoChange 참고) */
export function useChangeSavedPlacePhoto() {
  const invalidate = useInvalidatePhotos();
  return useMutation({
    mutationFn: ({ saved, file }: { saved: Pick<SavedPlace, "id" | "photo">; file: Blob }) => changeSavedPlacePhoto(saved, file, deps),
    // 바꾸는 중 삭제만 성공하고 등록이 실패해도 화면이 서버와 같아지도록 성공 · 실패 모두 다시 받습니다.
    onSettled: invalidate,
  });
}

/** 내 저장 장소 사진 삭제 (#293). 사진 파일까지 지워집니다. */
export function useRemoveSavedPlacePhoto() {
  const invalidate = useInvalidatePhotos();
  return useMutation({
    mutationFn: ({ savedPlaceId, photoId }: { savedPlaceId: string; photoId: string }) => savedPlaceApi.removePhoto(savedPlaceId, photoId),
    onSettled: invalidate,
  });
}
