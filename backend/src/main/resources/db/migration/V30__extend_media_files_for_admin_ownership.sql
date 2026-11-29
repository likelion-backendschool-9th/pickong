-- V28에서 추가한 사진 용도를 재사용하고 게시물 · 채팅 사진의 회원 소유권을 보존합니다.
ALTER TABLE media_files
    ALTER COLUMN user_id DROP NOT NULL,
    ADD COLUMN admin_id BIGINT,
    DROP CONSTRAINT ck_media_files_purpose,
    ADD CONSTRAINT fk_media_files_admin FOREIGN KEY (admin_id) REFERENCES admins (id) ON DELETE RESTRICT,
    ADD CONSTRAINT ck_media_files_owner_purpose CHECK (
        (user_id IS NOT NULL AND admin_id IS NULL AND purpose IN ('FEED', 'MESSAGE'))
        OR (user_id IS NULL AND admin_id IS NOT NULL AND purpose = 'ADMIN_PLACE_IMAGE')
    );
