-- 지도 공개 범위 (#147, backend_blueprint 8.1 #3 (a)). 내 저장 장소 · 게시물 첨부 장소를 다른 회원의 지도에 보여 줄지
-- PUBLIC(기본) | PRIVATE. ERD의 map_scope(내 지도에 어떤 장소를 볼지)와는 다른 설정입니다.
-- 이미 있는 행(알림 설정을 저장한 회원)은 기본값 PUBLIC으로 채워집니다.
-- V40은 #256(채팅 숨김 회원)이 써서 V41을 씀
ALTER TABLE user_settings
    ADD COLUMN map_visibility VARCHAR(10) NOT NULL DEFAULT 'PUBLIC';

ALTER TABLE user_settings
    ADD CONSTRAINT ck_user_settings_map_visibility CHECK (map_visibility IN ('PUBLIC', 'PRIVATE'));
