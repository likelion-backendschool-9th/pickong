import type { User } from "@/entities/user";

/** 프로필 사진 바꾸기에 필요한 작업. 화면에서는 실제 API를, 테스트에서는 가짜를 넘깁니다. */
export interface ProfileImageDeps {
  /** 사진 압축 · EXIF 제거 (shared/lib/image의 prepareImage) */
  prepare: (file: Blob) => Promise<Blob>;
  /** purpose PROFILE_IMAGE로 저장소에 올리고 확인까지 마친 사진 id (entities/media의 uploadPhoto) */
  upload: (file: Blob) => Promise<number>;
  /** PUT /me/profile-image: 올린 사진을 프로필 사진으로 붙이고 바뀐 내 정보를 받음 */
  attach: (mediaId: number) => Promise<User>;
}

/**
 * 프로필 사진 바꾸기 (#459): 압축 → 업로드(발급 · 저장소 PUT · 확인) → 프로필에 붙이기.
 * 압축 · 업로드가 실패하면 프로필은 건드리지 않아서 기존 사진이 그대로 남습니다.
 */
export async function changeProfileImage(file: Blob, deps: ProfileImageDeps): Promise<User> {
  const mediaId = await deps.upload(await deps.prepare(file));
  return deps.attach(mediaId);
}
