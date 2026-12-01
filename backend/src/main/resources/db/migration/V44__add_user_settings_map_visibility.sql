-- 지도 공개 범위 (#147, backend_blueprint 8.1 #3 (a)). 내 저장 장소 · 게시물 첨부 장소를 다른 회원의 지도에 보여 줄지
-- PUBLIC(기본) | PRIVATE. ERD의 map_scope(내 지도에 어떤 장소를 볼지)와는 다른 설정입니다.
-- 이미 있는 행(알림 설정을 저장한 회원)은 기본값 PUBLIC으로 채워집니다.
-- V40(#256) · V42(#200) · V43(#292, 저장 장소 사진)이 먼저라 V44를 씀. 처음 V41로 만들었지만 #310(V43)보다 뒤에 병합되면
-- 이미 V43을 적용한 DB가 V41을 순서 위반으로 거절해서 V43 뒤 번호로 바꿈
ALTER TABLE user_settings
    ADD COLUMN map_visibility VARCHAR(10) NOT NULL DEFAULT 'PUBLIC';

ALTER TABLE user_settings
    ADD CONSTRAINT ck_user_settings_map_visibility CHECK (map_visibility IN ('PUBLIC', 'PRIVATE'));
