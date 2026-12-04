package com.pickong.collection.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.collection.domain.model.CollectionVersion;
import com.pickong.collection.domain.model.CollectionVersionPlace;
import com.pickong.collection.domain.model.CollectionVersionPlace.Details;
import com.pickong.collection.domain.model.CollectionVersionPlace.OpeningHours;
import com.pickong.collection.domain.vo.PinColor;
import com.pickong.common.domain.GeoPoint;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class VersionSnapshotPolicyTest {
    private static final UUID FIRST = UUID.fromString("b76dda79-a8d6-4472-acbd-676155cee454");
    private static final UUID SECOND = UUID.fromString("b76dda79-a8d6-4472-acbd-676155cee455");

    @Test
    void fingerprintIsDeterministicWithoutNormalizingDistinctContent() {
        var place = place(FIRST, "ab", "c", 0.000000000000000001, "CAFE", null);
        byte[] base = hash("Title", null, List.of(place));
        assertThat(base).hasSize(32).isEqualTo(hash("Title", null, List.of(place)));
        assertThat(hash("Title", "", List.of(place))).isNotEqualTo(base);
        assertThat(hash("Title ", null, List.of(place))).isNotEqualTo(base);
        assertThat(hash("Title", null, List.of(place(FIRST, "a", "bc", 0.000000000000000001, "CAFE", null))))
                .isNotEqualTo(base);
        assertThat(hash("Title", null, List.of(place(FIRST, "ab", "c", 0.0, "CAFE", null)))).isNotEqualTo(base);
        assertThat(hash("Title", null, List.of(place(FIRST, "ab", "c", 0.000000000000000001, "ETC", null))))
                .isNotEqualTo(base);
    }

    @Test
    void orderedPlacesAndWhitelistedPublicDetailsAreCanonical() {
        var dayOne = new OpeningHours(1, 60, 120, false);
        var dayTwo = new OpeningHours(2, 0, 0, true);
        var first = place(FIRST, "Name", null, 1, "CAFE", new Details("123", "public", List.of(dayTwo, dayOne)));
        var equivalent = place(FIRST, "Name", null, 1, "CAFE", new Details("123", "public", List.of(dayOne, dayTwo)));
        var second = place(SECOND, "Other", null, 2, "CAFE", null);
        byte[] base = hash("T", null, List.of(first, second));
        assertThat(hash("T", null, List.of(equivalent, second))).isEqualTo(base);
        assertThat(hash("T", null, List.of(second, first))).isNotEqualTo(base);
        assertThat(hash("T", null, List.of(first))).isNotEqualTo(base);
        assertThat(hash("T", null, List.of(place(FIRST, "Name", null, 1, "CAFE", null), second))).isNotEqualTo(base);
    }

    @Test
    void fingerprintVersionAndDefensiveCopiesProtectReuse() {
        var place = place(FIRST, "Name", null, 1, "CAFE", null);
        byte[] value = hash("T", null, List.of(place));
        var unsupported = new CollectionVersion(1L, 2, 1, "T", null, PinColor.GREEN, null,
                (short) 2, value, OffsetDateTime.now(), List.of(place));
        assertThat(VersionSnapshotPolicy.matches(unsupported, value)).isFalse();
        byte[] unchanged = value.clone();
        value[0] ^= 1;
        unsupported.contentFingerprint()[1] ^= 1;
        assertThat(unsupported.contentFingerprint()).isEqualTo(unchanged);
        assertThat(unsupported.places()).containsExactly(place);
    }

    private static byte[] hash(String title, String description, List<CollectionVersionPlace> places) {
        return VersionSnapshotPolicy.fingerprint(title, description, PinColor.GREEN, null, places);
    }

    private static CollectionVersionPlace place(UUID uuid, String name, String address, double lat,
            String category, Details details) {
        return new CollectionVersionPlace(7, uuid, 0, name, address, new GeoPoint(lat, 127), category, details);
    }
}
