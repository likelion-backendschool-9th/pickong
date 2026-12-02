import type { SavedPlace, SavedPlacePhoto } from "@/entities/place";

/** 사진 바꾸기 · 올리기에 필요한 작업. 화면에서는 실제 API를, 테스트에서는 가짜를 넘깁니다. */
export interface PhotoChangeDeps {
  /** 사진 압축 · EXIF 제거 (shared/lib/image의 prepareImage) */
  prepare: (file: Blob) => Promise<Blob>;
  /** purpose SAVED_PLACE로 저장소에 올리고 확인까지 마친 사진 id (entities/media의 uploadPhoto) */
  upload: (file: Blob) => Promise<number>;
  addPhoto: (savedPlaceId: string, mediaId: number) => Promise<SavedPlacePhoto>;
  replacePhoto: (savedPlaceId: string, photoId: string, mediaId: number) => Promise<SavedPlacePhoto>;
}

/**
 * 내 저장 장소 사진 올리기 · 바꾸기 (#301). 파일 업로드(압축 → 저장소 → 확인)를 먼저 하고,
 * 사진이 없으면 등록(POST), 있으면 바꾸기(PUT …/photos/{photoId})를 한 번 부릅니다.
 * 바꾸기는 서버가 한 트랜잭션에서 처리해서, 어느 단계가 실패해도 기존 사진은 그대로 남습니다.
 * (예전처럼 삭제 → 등록을 따로 부르면 등록이 실패할 때 기존 사진이 이미 지워져 있었음, #310 리뷰)
 * 업로드만 되고 붙지 못한 사진은 정리 스케줄러 #307이 지웁니다.
 */
export async function changeSavedPlacePhoto(
  saved: Pick<SavedPlace, "id" | "photo">,
  file: Blob,
  deps: PhotoChangeDeps,
): Promise<SavedPlacePhoto> {
  const mediaId = await deps.upload(await deps.prepare(file));
  return saved.photo ? deps.replacePhoto(saved.id, saved.photo.id, mediaId) : deps.addPhoto(saved.id, mediaId);
}
