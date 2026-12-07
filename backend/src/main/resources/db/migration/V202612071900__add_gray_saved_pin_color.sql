-- 저장 핀 팔레트에 회색(GRAY)을 추가합니다 (#490). 방문 완료의 기본 색은 코드(PinColors)에서 GRAY로 바꿉니다.
-- 기존 회원 행은 그대로 둡니다. 행이 없는 회원만 새 기본 색을 봅니다.
ALTER TABLE user_saved_pin_colors
    DROP CONSTRAINT ck_user_saved_pin_colors_color,
    ADD CONSTRAINT ck_user_saved_pin_colors_color
        CHECK (pin_color IN ('LIME', 'WHITE', 'GRAY', 'AMBER', 'FOREST', 'ROSE', 'VIOLET', 'NAVY', 'INK'));
