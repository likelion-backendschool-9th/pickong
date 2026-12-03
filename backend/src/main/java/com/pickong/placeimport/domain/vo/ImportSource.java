package com.pickong.placeimport.domain.vo;

import java.util.Objects;

/**
 * 가져올 대상: 링크 또는 직접 붙여넣은 텍스트.
 *
 * @param value         받은 링크 또는 텍스트 원문
 * @param normalizedUrl 링크면 캐시 키로 쓰는 대표 주소 (UrlNormalizer). 텍스트면 null
 * @param platform      링크면 수집 방식. 텍스트면 null
 */
public record ImportSource(Type type, String value, String normalizedUrl, SourcePlatform platform) {

    public enum Type { URL, TEXT }

    public ImportSource {
        Objects.requireNonNull(type);
        Objects.requireNonNull(value);
        if ((type == Type.URL) != (normalizedUrl != null && platform != null)) {
            throw new IllegalArgumentException("링크만 대표 주소와 플랫폼이 있습니다.");
        }
    }

    public static ImportSource url(String value, NormalizedUrl normalized) {
        return new ImportSource(Type.URL, value, normalized.url(), normalized.platform());
    }

    public static ImportSource text(String value) {
        return new ImportSource(Type.TEXT, value, null, null);
    }

    public boolean isUrl() {
        return type == Type.URL;
    }
}
