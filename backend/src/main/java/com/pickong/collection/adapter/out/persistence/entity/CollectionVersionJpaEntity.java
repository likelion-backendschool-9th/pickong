package com.pickong.collection.adapter.out.persistence.entity;

import com.pickong.collection.domain.model.CollectionVersion;
import com.pickong.collection.domain.model.CollectionVersionPlace;
import com.pickong.collection.domain.vo.PinColor;
import jakarta.persistence.*;
import java.time.OffsetDateTime;
import java.util.List;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Immutable
@Table(name = "collection_versions")
public class CollectionVersionJpaEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "collection_id", nullable = false)
    private long collectionId;
    @Column(name = "version_no", nullable = false)
    private int versionNo;
    @Column(nullable = false, length = 50)
    private String title;
    private String description;
    @Column(name = "place_count", nullable = false)
    private int placeCount;
    @Column(name = "pin_color", nullable = false, length = 10)
    @Enumerated(EnumType.STRING)
    private PinColor pinColor;
    @Column(name = "pin_icon", length = 30)
    private String pinIcon;
    @Column(name = "fingerprint_version", nullable = false)
    private short fingerprintVersion;
    @Column(name = "content_fingerprint", nullable = false, columnDefinition = "bytea")
    private byte[] contentFingerprint;
    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    public static CollectionVersionJpaEntity insertFrom(CollectionVersion version) {
        var row = new CollectionVersionJpaEntity();
        row.collectionId = version.collectionId();
        row.versionNo = version.versionNo();
        row.title = version.title();
        row.description = version.description();
        row.placeCount = version.placeCount();
        row.pinColor = version.pinColor();
        row.pinIcon = version.pinIcon();
        row.fingerprintVersion = version.fingerprintVersion();
        row.contentFingerprint = version.contentFingerprint();
        row.createdAt = version.createdAt();
        return row;
    }

    public CollectionVersion toDomain(List<CollectionVersionPlace> places) {
        if (placeCount != places.size()) {
            throw new IllegalStateException("Incomplete collection version " + id);
        }
        return new CollectionVersion(id, collectionId, versionNo, title, description, pinColor, pinIcon,
                fingerprintVersion, contentFingerprint, createdAt, places);
    }
}
