-- 그룹 채팅방 대표 사진 (선택). 채팅 사진처럼 비공개 저장소에 두고, 참여 중인 사람만 서명된 주소로 봅니다.
-- 사진이 없으면(NULL) 화면이 참여자 얼굴을 보여 줍니다. 1:1에는 둘 수 없습니다.

-- 사진 용도에 그룹 사진(GROUP_IMAGE)을 더합니다. 회원 소유 규칙은 V30과 같습니다.
ALTER TABLE media_files
    DROP CONSTRAINT ck_media_files_owner_purpose,
    ADD CONSTRAINT ck_media_files_owner_purpose CHECK (
        (user_id IS NOT NULL AND admin_id IS NULL AND purpose IN ('FEED', 'MESSAGE', 'GROUP_IMAGE'))
        OR (user_id IS NULL AND admin_id IS NOT NULL AND purpose = 'ADMIN_PLACE_IMAGE')
    );

ALTER TABLE conversations ADD COLUMN image_media_id BIGINT;
ALTER TABLE conversations
    ADD CONSTRAINT fk_conversations_image_media FOREIGN KEY (image_media_id) REFERENCES media_files (id) ON DELETE SET NULL,
    ADD CONSTRAINT ck_conversations_image_group CHECK (type = 'GROUP' OR image_media_id IS NULL);
