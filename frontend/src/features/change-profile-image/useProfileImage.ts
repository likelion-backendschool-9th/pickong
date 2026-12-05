import { useMutation, useQueryClient } from "@tanstack/react-query";
import { uploadPhoto } from "@/entities/media";
import { userApi, userKeys, type User } from "@/entities/user";
import { prepareImage } from "@/shared/lib/image";
import { changeProfileImage, type ProfileImageDeps } from "./profileImage";

const deps: ProfileImageDeps = {
  prepare: prepareImage,
  upload: async (file) => (await uploadPhoto(file, "PROFILE_IMAGE")).mediaId,
  attach: userApi.changeProfileImage,
};

/** 내 정보 캐시를 받은 값으로 바꾸고, 내 프로필 화면은 다시 받습니다. */
function useApplyMe() {
  const qc = useQueryClient();
  return (me: User) => {
    qc.setQueryData(userKeys.me(), me);
    return qc.invalidateQueries({ queryKey: userKeys.detail(me.username) });
  };
}

/** 프로필 사진 바꾸기 (#459): 고른 파일을 줄여 올리고 프로필에 붙입니다. 가입 직후 온보딩에서도 씁니다. */
export function useChangeProfileImage() {
  const apply = useApplyMe();
  return useMutation({ mutationFn: (file: Blob) => changeProfileImage(file, deps), onSuccess: apply });
}

/** 기본 이미지로 되돌리기 (#459) */
export function useRemoveProfileImage() {
  const apply = useApplyMe();
  return useMutation({ mutationFn: userApi.removeProfileImage, onSuccess: apply });
}
