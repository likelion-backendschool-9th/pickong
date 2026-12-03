-- 신고 증거 사진 (#362)
-- 게시물 신고를 받는 순간 그 게시물에 붙어 있던 사진을 기록합니다. 스냅샷(reports.snapshot)은 글만 담고,
-- 사진 파일은 스냅샷에 복사할 수 없어서 사진 id를 여기에 남깁니다.
-- 작성자가 게시물을 지워도 처리 대기(PENDING) 신고의 사진은 정리 스케줄러 · 사진 삭제 API가 지우지 않습니다(서버 코드가 이 표를 보고 판단).
--
-- 외래키를 RESTRICT가 아니라 CASCADE로 둔 이유
--   - 정리 스케줄러는 저장소 파일을 먼저 지우고 DB 기록을 지워서, RESTRICT는 파일을 지키지 못함 (그래서 서버 코드가 먼저 걸러 냄)
--   - RESTRICT는 "처리 대기일 때만" 같은 조건을 걸 수 없어, 신고 처리가 끝난 뒤에도 사진이 영원히 남음
--   → 신고가 처리되면 사진은 다른 고아 사진처럼 정리되고, 사진이 지워질 때 이 줄도 같이 지워짐
-- V53 · V54 · V55는 열린 PR(#336 · #341 · #350)이 씀

CREATE TABLE report_media (
    report_id     BIGINT NOT NULL REFERENCES reports (id) ON DELETE CASCADE,
    media_file_id BIGINT NOT NULL REFERENCES media_files (id) ON DELETE CASCADE,
    -- 스냅샷 글의 [사진 n] 순서와 같은 사진 순서 (1부터)
    sort_order    INT    NOT NULL CHECK (sort_order >= 1),
    CONSTRAINT pk_report_media PRIMARY KEY (report_id, media_file_id)
);

-- 정리 스케줄러 · 사진 삭제 API가 "이 사진이 처리 대기 신고의 증거인지" 확인할 때 씀
CREATE INDEX ix_report_media_media_file ON report_media (media_file_id);
