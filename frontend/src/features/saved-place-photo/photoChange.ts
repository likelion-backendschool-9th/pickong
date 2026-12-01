import type { SavedPlace, SavedPlacePhoto } from "@/entities/place";

/** 사진 바꾸기 · 올리기에 필요한 작업. 화면에서는 실제 API를, 테스트에서는 가짜를 넘깁니다. */
export interface PhotoChangeDeps {
  /** 사진 압축 · EXIF 제거 (shared/lib/image의 prepareImage) */
  prepare: (file: Blob) => Promise<Blob>;
  /** purpose SAVED_PLACE로 저장소에 올리고 확인까지 마친 사진 id (entities/media의 uploadPhoto) */
  upload: (file: Blob) => Promise<number>;
  addPhoto: (savedPlaceId: string, mediaId: number) => Promise<SavedPlacePhoto>;
  removePhoto: (savedPlaceId: string, photoId: string) => Promise<void>;
}

/**
 * 내 저장 장소 사진 올리기 · 바꾸기 (#301). 지금은 장소당 1장이라 서버는 사진이 있으면 등록을 409로 거절합니다.
 * 그래서 바꿀 때는 기존 사진을 지운 뒤 새 사진을 붙입니다(삭제 → 등록).
 * 다만 파일 업로드(압축 → 저장소 → 확인)를 가장 먼저 해서, 업로드가 실패하면 기존 사진은 그대로 남습니다.
 * 기존 사진이 사라질 수 있는 때는 삭제 뒤 등록이 실패하는 경우뿐입니다(올린 파일은 정리 스케줄러 #307이 지움).
 */
export async function changeSavedPlacePhoto(
  saved: Pick<SavedPlace, "id" | "photo">,
  file: Blob,
  deps: PhotoChangeDeps,
): Promise<SavedPlacePhoto> {
  const mediaId = await deps.upload(await deps.prepare(file));
  if (saved.photo) await deps.removePhoto(saved.id, saved.photo.id);
  return deps.addPhoto(saved.id, mediaId);
}
