package com.pickong.savedplace.adapter.out.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * saved_place_photos 테이블 JPA 엔티티 (V43, #292). 저장 장소에 회원이 직접 올린 사진 연결.
 * 사진 파일 자체는 media 모듈의 media_files에 있고, 여기에는 그 id(media_id)만 둡니다.
 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "saved_place_photos")
public class SavedPlacePhotoJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "saved_place_id", nullable = false, updatable = false)
    private Long savedPlaceId;

    /** media_files.id. UNIQUE: 사진 한 장은 저장 장소 하나에만 */
    @Column(name = "media_id", nullable = false, updatable = false)
    private Long mediaId;

    /** 0부터. UNIQUE(saved_place_id, position) */
    @Column(name = "position", nullable = false)
    private short position;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    public static SavedPlacePhotoJpaEntity create(long savedPlaceId, long mediaId, int position, OffsetDateTime createdAt) {
        SavedPlacePhotoJpaEntity entity = new SavedPlacePhotoJpaEntity();
        entity.savedPlaceId = savedPlaceId;
        entity.mediaId = mediaId;
        entity.position = (short) position;
        entity.createdAt = createdAt;
        return entity;
    }
}
