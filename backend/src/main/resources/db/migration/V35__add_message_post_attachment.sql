-- 채팅 게시물 공유 첨부 (#241). 메시지에는 게시물 id만 두고, 카드는 볼 때마다 보는 사람의 권한으로 보여 줌 (common 5.13)
-- dev의 V33(회원 차단 목록), #238(장소 첨부)의 V34 다음인 V35를 씀

-- 1. 게시물 첨부. 게시물이 지워지면 메시지는 남기고 게시물만 비움 (카드는 '볼 수 없는 게시물')
ALTER TABLE messages ADD COLUMN attachment_feed_id BIGINT;
ALTER TABLE messages
    ADD CONSTRAINT fk_messages_attachment_feed FOREIGN KEY (attachment_feed_id) REFERENCES feeds (id) ON DELETE SET NULL;

-- 게시물을 지울 때 그 게시물을 붙인 메시지를 찾는 FK 인덱스 (게시물을 붙인 메시지만)
CREATE INDEX ix_messages_attachment_feed ON messages (attachment_feed_id) WHERE attachment_feed_id IS NOT NULL;

-- 2. 첨부 규칙: 종류마다 그 종류의 id만. 장소 · 게시물은 지워지면 null도 허용
ALTER TABLE messages DROP CONSTRAINT ck_messages_attachment;
ALTER TABLE messages ADD CONSTRAINT ck_messages_attachment CHECK (
    (attachment_type IS NULL
        AND attachment_media_id IS NULL AND attachment_place_id IS NULL AND attachment_feed_id IS NULL)
    OR (attachment_type = 'IMAGE'
        AND attachment_media_id IS NOT NULL AND attachment_place_id IS NULL AND attachment_feed_id IS NULL)
    OR (attachment_type = 'PLACE' AND attachment_media_id IS NULL AND attachment_feed_id IS NULL)
    OR (attachment_type = 'POST' AND attachment_media_id IS NULL AND attachment_place_id IS NULL)
);
-- 본문 규칙(ck_messages_body)은 그대로: 첨부(attachment_type)가 있으면 본문은 선택
