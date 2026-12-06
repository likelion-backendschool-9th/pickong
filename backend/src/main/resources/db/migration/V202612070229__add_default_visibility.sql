-- 기본 공개 범위 (#482, common '설정')
-- 새 게시물 · 새 컬렉션 화면이 처음 고르는 공개 범위. 회원이 설정에서 따로 고릅니다.
-- 기본값은 이 설정 전의 화면 동작 그대로입니다: 게시물 = 전체 공개, 컬렉션 = 비공개(장소 저장 중 바로 만드는 컬렉션이 갑자기 공개되지 않게).
-- 서버는 값만 저장하고, 만들기 요청은 지금처럼 공개 범위를 직접 보냅니다.
ALTER TABLE user_settings
    ADD COLUMN default_feed_visibility       VARCHAR(20) DEFAULT 'PUBLIC'  NOT NULL,
    ADD COLUMN default_collection_visibility VARCHAR(20) DEFAULT 'PRIVATE' NOT NULL,
    ADD CONSTRAINT ck_user_settings_default_feed_visibility CHECK (default_feed_visibility IN ('PUBLIC', 'FOLLOWERS', 'PRIVATE')),
    ADD CONSTRAINT ck_user_settings_default_collection_visibility CHECK (default_collection_visibility IN ('PUBLIC', 'FOLLOWERS', 'PRIVATE'));
