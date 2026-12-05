-- 프로필 사진 업로드 용도 PROFILE_IMAGE 추가 (#459)
-- 회원이 올리는 사진 용도 목록에 PROFILE_IMAGE를 넣습니다. 관리자 사진(ADMIN_PLACE_IMAGE) 규칙은 그대로입니다.
ALTER TABLE media_files DROP CONSTRAINT ck_media_files_owner_purpose;
ALTER TABLE media_files ADD CONSTRAINT ck_media_files_owner_purpose CHECK (
    ((user_id IS NOT NULL) AND (admin_id IS NULL)
        AND (purpose IN ('FEED', 'MESSAGE', 'GROUP_IMAGE', 'SAVED_PLACE', 'PROFILE_IMAGE')))
    OR ((user_id IS NULL) AND (admin_id IS NOT NULL) AND (purpose = 'ADMIN_PLACE_IMAGE'))
);
