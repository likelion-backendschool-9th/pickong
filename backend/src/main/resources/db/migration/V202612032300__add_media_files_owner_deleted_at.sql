-- 작성자가 지웠지만 처리 대기 신고의 증거라 보존하는 사진 (#362)
-- 값이 있으면 작성자에게는 없는 사진(404). 기록 · 파일은 신고가 처리된 뒤 정리 스케줄러가 지움
ALTER TABLE media_files ADD COLUMN owner_deleted_at TIMESTAMPTZ;
