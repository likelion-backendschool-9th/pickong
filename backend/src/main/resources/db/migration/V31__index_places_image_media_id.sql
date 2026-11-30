-- Soft-deleted places retain their image references and still participate in occupancy checks.
CREATE INDEX ix_places_image_media_id ON places (image_media_id)
    WHERE image_media_id IS NOT NULL;
