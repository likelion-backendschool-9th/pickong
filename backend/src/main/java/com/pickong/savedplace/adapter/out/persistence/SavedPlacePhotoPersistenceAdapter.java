package com.pickong.savedplace.adapter.out.persistence;

import com.pickong.savedplace.adapter.out.persistence.entity.SavedPlacePhotoJpaEntity;
import com.pickong.savedplace.adapter.out.persistence.repository.SavedPlacePhotoJpaRepository;
import com.pickong.savedplace.application.port.out.SavedPlacePhotoPort;
import java.time.OffsetDateTime;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class SavedPlacePhotoPersistenceAdapter implements SavedPlacePhotoPort {

    /** saved_places는 이 모듈의 테이블입니다. 행 잠금만 하고 값은 읽지 않습니다 */
    private static final String LOCK_MINE = "SELECT id FROM saved_places WHERE id = ? AND user_id = ? FOR UPDATE";
    private static final String MEDIA_ID = "SELECT media_id FROM saved_place_photos WHERE id = ? AND saved_place_id = ?";
    private static final String DELETE = "DELETE FROM saved_place_photos WHERE id = ?";
    private static final String REPLACE_MEDIA = "UPDATE saved_place_photos SET media_id = ?, created_at = ? WHERE id = ?";

    private final SavedPlacePhotoJpaRepository repository;
    private final JdbcTemplate jdbc;

    public SavedPlacePhotoPersistenceAdapter(SavedPlacePhotoJpaRepository repository, JdbcTemplate jdbc) {
        this.repository = repository;
        this.jdbc = jdbc;
    }

    @Override
    public boolean lockMine(long userId, long savedPlaceId) {
        return !jdbc.queryForList(LOCK_MINE, Long.class, savedPlaceId, userId).isEmpty();
    }

    @Override
    public int countPhotos(long savedPlaceId) {
        return Math.toIntExact(repository.countBySavedPlaceId(savedPlaceId));
    }

    @Override
    public boolean isAttached(long mediaId) {
        return repository.existsByMediaId(mediaId);
    }

    @Override
    public long insert(long savedPlaceId, long mediaId, int position, OffsetDateTime createdAt) {
        return repository.save(SavedPlacePhotoJpaEntity.create(savedPlaceId, mediaId, position, createdAt)).getId();
    }

    @Override
    public Optional<Long> findMediaId(long savedPlaceId, long photoId) {
        return jdbc.queryForList(MEDIA_ID, Long.class, photoId, savedPlaceId).stream().findFirst();
    }

    @Override
    public void delete(long photoId) {
        jdbc.update(DELETE, photoId);
    }

    @Override
    public void replaceMedia(long photoId, long mediaId, OffsetDateTime createdAt) {
        jdbc.update(REPLACE_MEDIA, mediaId, createdAt, photoId);
    }
}
