-- 지도 표시 범위 (#300). 내 지도(지도탭)에 어떤 핀을 그릴지 회원이 고른 값. ERD user_settings.map_scope 그대로
--   MINE_AND_FEED(기본): 내 장소(찜콩한 장소) + 내가 볼 수 있는 게시물에 올라간 장소
--   ALL: 내 장소 + 게시물 장소 + SYSTEM 장소
--   MINE_ONLY: 내 장소만
-- 남에게 내 핀을 보여 줄지(지도 공개 범위, #299)와는 다른 설정이며 그 기능은 폐기됨
-- 이미 있는 행(알림 설정을 저장한 회원)은 기본값 MINE_AND_FEED로 채워짐
-- V46(#크리에이터) · V47(#319 알림) · V49(#308)가 열린 PR에서 쓰여 V50을 씀
ALTER TABLE user_settings
    ADD COLUMN map_scope VARCHAR(20) NOT NULL DEFAULT 'MINE_AND_FEED';

ALTER TABLE user_settings
    ADD CONSTRAINT ck_user_settings_map_scope CHECK (map_scope IN ('MINE_AND_FEED', 'ALL', 'MINE_ONLY'));
