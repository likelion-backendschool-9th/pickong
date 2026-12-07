-- #502 관리자 역할 3단계(최고 관리자 · 관리자 · 스태프)와 관리자 계정 관리
-- 1) CS(조회 전용)를 STAFF(회원 관리 담당)로 바꿉니다. 권한이 달라져서 이름도 바꿉니다.
ALTER TABLE admins DROP CONSTRAINT ck_admins_role;
UPDATE admins SET role = 'STAFF' WHERE role = 'CS';
ALTER TABLE admins ADD CONSTRAINT ck_admins_role CHECK (role IN ('SUPER_ADMIN', 'OPERATOR', 'STAFF'));

-- 2) 삭제는 행을 지우지 않고 상태로 남깁니다. admin_action_logs가 관리자를 RESTRICT로 참조하기 때문입니다.
--    DISABLED = 정지(상위 관리자가 해제할 수 있음), DELETED = 삭제(되돌릴 수 없음, 아이디도 다시 쓰지 않음)
ALTER TABLE admins DROP CONSTRAINT ck_admins_status;
ALTER TABLE admins ADD CONSTRAINT ck_admins_status CHECK (status IN ('ACTIVE', 'DISABLED', 'DELETED'));

-- 3) 상태를 바꾼 사유와 시각, 계정을 만든 관리자, 마지막 로그인
ALTER TABLE admins
    ADD COLUMN status_reason     VARCHAR(200),
    ADD COLUMN status_changed_at TIMESTAMPTZ,
    ADD COLUMN created_by        BIGINT,
    ADD COLUMN last_login_at     TIMESTAMPTZ;

ALTER TABLE admins
    ADD CONSTRAINT fk_admins_created_by FOREIGN KEY (created_by) REFERENCES admins (id) ON DELETE RESTRICT,
    -- 사유는 정지 · 삭제 상태에서만 있습니다. 공백만인 사유는 거절합니다.
    ADD CONSTRAINT ck_admins_status_reason CHECK (
        (status = 'ACTIVE' AND status_reason IS NULL)
        OR (status <> 'ACTIVE' AND (status_reason IS NULL OR btrim(status_reason) <> '')));
