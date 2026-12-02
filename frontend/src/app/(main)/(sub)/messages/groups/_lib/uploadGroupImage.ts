import { uploadPhoto } from "@/entities/media";
import { prepareImage } from "@/shared/lib/image";

/**
 * 그룹 대표 사진 올리기: 줄이기 · EXIF 제거(8.9) → 그룹 사진(GROUP_IMAGE, 비공개 저장소)으로 올리고 확인 → 사진 id.
 * 그룹 만들기와 채팅방 설정에서 씁니다.
 */
export async function uploadGroupImage(file: Blob): Promise<string> {
  const photo = await uploadPhoto(await prepareImage(file), "GROUP_IMAGE");
  return String(photo.mediaId);
}
