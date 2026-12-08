package com.pickong.collection.domain.policy;

import com.pickong.collection.domain.model.CollectionVersion;
import com.pickong.collection.domain.model.CollectionVersionPlace;
import com.pickong.collection.domain.model.CollectionVersionPlace.Details;
import com.pickong.collection.domain.model.CollectionVersionPlace.OpeningHours;
import com.pickong.collection.domain.vo.PinColor;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.List;

public final class VersionSnapshotPolicy {
    /** 2: 장소 대표 사진 주소를 포함 (#352 후속). 1로 만든 옛 버전은 사진이 없어 같은 내용이어도 새 버전을 만듭니다. */
    public static final short FINGERPRINT_VERSION = 2;

    private VersionSnapshotPolicy() {}

    public static boolean matches(CollectionVersion version, byte[] fingerprint) {
        return version.fingerprintVersion() == FINGERPRINT_VERSION
                && Arrays.equals(version.contentFingerprint(), fingerprint);
    }

    /** Ordered, length-prefixed UTF-8 fields; -1 is null. Coordinates use exact IEEE 754 binary values. */
    public static byte[] fingerprint(String title, String description, PinColor pinColor, String pinIcon,
            List<CollectionVersionPlace> places) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (var data = new DataOutputStream(new DigestOutputStream(OutputStream.nullOutputStream(), digest))) {
                data.writeShort(FINGERPRINT_VERSION);
                text(data, title);
                text(data, description);
                text(data, pinColor.name());
                text(data, pinIcon);
                data.writeInt(places.size());
                for (var place : places) {
                    data.writeInt(place.position());
                    data.writeLong(place.placePublicId().getMostSignificantBits());
                    data.writeLong(place.placePublicId().getLeastSignificantBits());
                    text(data, place.name());
                    text(data, place.address());
                    data.writeDouble(place.location().latitude());
                    data.writeDouble(place.location().longitude());
                    text(data, place.category());
                    details(data, place.details());
                    text(data, place.imageUrl());
                }
            }
            return digest.digest();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is required", e);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void details(DataOutputStream data, Details details) throws IOException {
        text(data, details == null ? null : details.phone());
        text(data, details == null ? null : details.description());
        List<OpeningHours> hours = details == null ? List.of() : details.businessHours();
        data.writeInt(hours.size());
        for (var day : hours) {
            data.writeInt(day.dayOfWeek());
            data.writeInt(day.openTime());
            data.writeInt(day.closeTime());
            data.writeBoolean(day.closed());
        }
    }

    private static void text(DataOutputStream data, String field) throws IOException {
        if (field == null) {
            data.writeInt(-1);
        } else {
            byte[] encoded = field.getBytes(StandardCharsets.UTF_8);
            data.writeInt(encoded.length);
            data.write(encoded);
        }
    }
}
