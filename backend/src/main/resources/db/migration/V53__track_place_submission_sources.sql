-- 제보 스냅샷이 원본 장소 삭제 후에도 남도록 FK 없이 공개 ID를 보존합니다.
ALTER TABLE place_submissions ADD COLUMN source_place_public_id UUID;

CREATE UNIQUE INDEX ux_place_submissions_active_source
    ON place_submissions (source_place_public_id)
    WHERE source_place_public_id IS NOT NULL AND status IN ('PENDING', 'APPROVED');
