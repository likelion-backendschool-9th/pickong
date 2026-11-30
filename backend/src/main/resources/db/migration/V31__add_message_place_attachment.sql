-- 채팅 장소 첨부 (#236). 메시지에는 장소 id만 두고, 카드는 볼 때마다 지금 장소 정보로 보여 줌 (common 5.9)
-- V29는 #235(회원 차단) · #216(관리자 지도 관리), V30은 #216이 쓰고 있어 V31을 씀

-- 1. 장소 첨부. 장소가 지워지면 메시지는 남기고 장소만 비움 (카드는 '찾을 수 없는 장소')
ALTER TABLE messages ADD COLUMN attachment_place_id BIGINT;
ALTER TABLE messages
    ADD CONSTRAINT fk_messages_attachment_place FOREIGN KEY (attachment_place_id) REFERENCES places (id) ON DELETE SET NULL;

-- 장소를 지울 때 그 장소를 붙인 메시지를 찾는 FK 인덱스 (장소를 붙인 메시지만)
CREATE INDEX ix_messages_attachment_place ON messages (attachment_place_id) WHERE attachment_place_id IS NOT NULL;

-- 2. 첨부 규칙: 사진은 사진 id만, 장소는 장소 id만(지워지면 null도 허용). 첨부가 없으면 둘 다 없음
ALTER TABLE messages DROP CONSTRAINT ck_messages_attachment;
ALTER TABLE messages ADD CONSTRAINT ck_messages_attachment CHECK (
    (attachment_type IS NULL AND attachment_media_id IS NULL AND attachment_place_id IS NULL)
    OR (attachment_type = 'IMAGE' AND attachment_media_id IS NOT NULL AND attachment_place_id IS NULL)
    OR (attachment_type = 'PLACE' AND attachment_media_id IS NULL)
);
-- 본문 규칙(ck_messages_body)은 그대로: 첨부(attachment_type)가 있으면 본문은 선택
