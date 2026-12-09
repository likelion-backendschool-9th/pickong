ALTER TABLE user_inquiries
    ADD COLUMN issue_kind VARCHAR(30),
    ADD COLUMN root_cause VARCHAR(30),
    ADD COLUMN classified_by BIGINT REFERENCES admins(id),
    ADD COLUMN classified_at TIMESTAMPTZ,
    ADD CONSTRAINT ck_user_inquiries_analysis CHECK (
        (issue_kind IS NULL AND root_cause IS NULL AND classified_by IS NULL AND classified_at IS NULL) OR
        (issue_kind IS NOT NULL AND root_cause IS NOT NULL AND
         issue_kind IN ('BUG', 'USABILITY', 'POLICY', 'FEATURE_REQUEST', 'OTHER') AND
         root_cause IN ('PRODUCT', 'INFORMATION', 'POLICY', 'EXTERNAL', 'UNKNOWN') AND
         classified_by IS NOT NULL AND classified_at IS NOT NULL)
    );

