package com.pickong.collection.adapter.out.persistence.entity;

import com.pickong.collection.domain.model.CollectionVersionPlace;
import com.pickong.collection.domain.model.CollectionVersionPlace.Details;
import com.pickong.common.domain.GeoPoint;
import jakarta.persistence.*;
import java.nio.ByteBuffer;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.ColumnTransformer;
import org.hibernate.annotations.Immutable;
import tools.jackson.databind.json.JsonMapper;

@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Immutable
@Table(name = "collection_version_places")
public class CollectionVersionPlaceJpaEntity {
    private static final int POINT_HEADER_BYTES = 1 + Integer.BYTES;

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "version_id", nullable = false)
    private long versionId;
    @Column(name = "place_id", nullable = false)
    private long placeId;
    @Column(name = "place_public_id", nullable = false)
    private UUID placePublicId;
    @Column(nullable = false)
    private int position;
    @Column(name = "place_name", nullable = false, columnDefinition = "text")
    private String name;
    @Column(columnDefinition = "text")
    private String address;
    @Column(name = "location", columnDefinition = "geography(Point,4326)", nullable = false)
    @ColumnTransformer(read = "ST_AsBinary(location::geometry, 'XDR')",
            write = "ST_SetSRID(ST_GeomFromWKB(?), 4326)::geography")
    private byte[] location;
    @Column(nullable = false, length = 30)
    private String category;
    @Column(name = "detail_snapshot", columnDefinition = "jsonb")
    @ColumnTransformer(read = "CAST(detail_snapshot AS text)", write = "CAST(? AS jsonb)")
    private String detailSnapshot;
    @Column(name = "image_url", columnDefinition = "text")
    private String imageUrl;
    @Column(name = "image_media_id")
    private Long imageMediaId;
    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    public static CollectionVersionPlaceJpaEntity insertFrom(long versionId, CollectionVersionPlace place,
            OffsetDateTime createdAt, JsonMapper json) {
        var row = new CollectionVersionPlaceJpaEntity();
        row.versionId = versionId;
        row.placeId = place.placeId();
        row.placePublicId = place.placePublicId();
        row.position = place.position();
        row.name = place.name();
        row.address = place.address();
        // WKB XDR point (big-endian, type 1). Binary coordinates avoid rounding in a WKT conversion.
        row.location = ByteBuffer.allocate(POINT_HEADER_BYTES + 2 * Double.BYTES)
                .put((byte) 0).putInt(1).putDouble(place.location().longitude()).putDouble(place.location().latitude())
                .array();
        row.category = place.category();
        row.detailSnapshot = place.details() == null ? null : json.writeValueAsString(place.details());
        row.imageUrl = place.imageUrl();
        row.imageMediaId = place.imageMediaId();
        row.createdAt = createdAt;
        return row;
    }

    public CollectionVersionPlace toDomain(JsonMapper json) {
        var coordinates = ByteBuffer.wrap(location).position(POINT_HEADER_BYTES);
        double longitude = coordinates.getDouble();
        double latitude = coordinates.getDouble();
        return new CollectionVersionPlace(placeId, placePublicId, position, name, address,
                new GeoPoint(latitude, longitude), category,
                detailSnapshot == null ? null : json.readValue(detailSnapshot, Details.class), imageUrl, imageMediaId);
    }
}
