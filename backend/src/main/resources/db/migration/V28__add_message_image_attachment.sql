-- 채팅 사진 첨부 (#230). 채팅 사진은 공개 주소가 없는 버킷에 두고 참여자만 서명된 주소로 봄 (common 5.10)
-- V26 · V27은 #229가 쓰고 있어 V28을 씀

-- 1. 사진 용도. 용도마다 버킷(공개 · 비공개)과 파일 이름 앞부분이 정해짐. 지금까지 올린 사진은 모두 게시물용
ALTER TABLE media_files ADD COLUMN purpose VARCHAR(20) NOT NULL DEFAULT 'FEED';
ALTER TABLE media_files ADD CONSTRAINT ck_media_files_purpose CHECK (purpose IN ('FEED', 'MESSAGE'));

-- 2. 메시지 첨부. 지금은 사진(IMAGE)만. 장소 첨부는 attachment_type에 PLACE와 장소 컬럼을 더해 같은 자리에 붙임
ALTER TABLE messages ADD COLUMN attachment_type VARCHAR(20);
ALTER TABLE messages ADD COLUMN attachment_media_id BIGINT;

-- 사진 기록은 메시지가 있는 동안 지우지 못하게 함 (RESTRICT). 정리는 #171과 함께
ALTER TABLE messages
    ADD CONSTRAINT fk_messages_attachment_media FOREIGN KEY (attachment_media_id) REFERENCES media_files (id) ON DELETE RESTRICT;

-- 사진 한 장은 메시지 하나에만. 앱의 확인(MESSAGE_IMAGE_IN_USE)을 동시 요청이 지나쳐도 DB가 한 번 더 막음
ALTER TABLE messages ADD CONSTRAINT uk_messages_attachment_media UNIQUE (attachment_media_id);

ALTER TABLE messages ADD CONSTRAINT ck_messages_attachment CHECK (
    (attachment_type IS NULL AND attachment_media_id IS NULL)
    OR (attachment_type = 'IMAGE' AND attachment_media_id IS NOT NULL)
);

-- 3. 본문 규칙: TEXT는 본문 1~2,000자 또는 첨부(첨부가 있으면 본문은 선택). SYSTEM은 그대로(첨부 없음)
ALTER TABLE messages DROP CONSTRAINT ck_messages_body;
ALTER TABLE messages ADD CONSTRAINT ck_messages_body CHECK (
    (type = 'TEXT' AND system_payload IS NULL
        AND (content IS NULL OR char_length(content) BETWEEN 1 AND 2000)
        AND (content IS NOT NULL OR attachment_type IS NOT NULL))
    OR (type = 'SYSTEM' AND content IS NULL AND system_payload IS NOT NULL AND attachment_type IS NULL)
);
