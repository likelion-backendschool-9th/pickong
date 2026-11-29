package com.pickong.savedplace.domain.vo;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Set;

/**
 * 처음 저장한 경로. 한 번 정하면 다시 저장해도 바뀌지 않습니다.
 *
 * @param type   출처 종류
 * @param refId  출처의 내부 id. FEED면 게시물, COLLECTION이면 컬렉션 id이고 그 밖에는 없습니다 (없을 수 있음)
 * @param label  화면에 보여 줄 문구. 100자를 넘으면 자릅니다 (ERD source_label VARCHAR(100))
 * @param url    LINK_IMPORT일 때만. 원문 주소 (host가 있는 http · https 절대 주소만, 앞뒤 공백 제거)
 */
public record SavedPlaceOrigin(SavedPlaceSource type, Long refId, String label, String url) {

    static final int MAX_LABEL_LENGTH = 100;

    /** 원문 주소 최대 길이. 이보다 길면 저장하지 않습니다. */
    static final int MAX_URL_LENGTH = 2048;

    private static final Set<String> WEB_SCHEMES = Set.of("http", "https");

    /** ERD 제약 ④처럼 종류에 맞지 않는 값은 지우고, 문구를 다듬습니다. */
    public SavedPlaceOrigin {
        if (type == null) {
            type = SavedPlaceSource.SEARCH;
        }
        if (type != SavedPlaceSource.FEED && type != SavedPlaceSource.COLLECTION) {
            refId = null;
        }
        url = type == SavedPlaceSource.LINK_IMPORT ? webUrlOrNull(url) : null;
        label = normalizeLabel(label);
    }

    /** 출처를 보내지 않았을 때: 검색 · 지도에서 직접 저장 */
    public static SavedPlaceOrigin direct() {
        return new SavedPlaceOrigin(SavedPlaceSource.SEARCH, null, null, null);
    }

    /** 출처 게시물 내부 id. FEED가 아니면 없습니다. */
    public Long feedId() {
        return type == SavedPlaceSource.FEED ? refId : null;
    }

    /** 출처 컬렉션 내부 id. COLLECTION이 아니면 없습니다. */
    public Long collectionId() {
        return type == SavedPlaceSource.COLLECTION ? refId : null;
    }

    private static String normalizeLabel(String label) {
        if (label == null || label.isBlank()) {
            return null;
        }
        String trimmed = label.strip();
        return trimmed.length() > MAX_LABEL_LENGTH ? trimmed.substring(0, MAX_LABEL_LENGTH) : trimmed;
    }

    /**
     * 링크 가져오기는 원문 URL만 저장합니다. 작업 id 같은 값은 버립니다.
     * URI로 파싱해 scheme이 http · https이고 host가 있는 절대 주소만 받습니다. 사용자 정보(user@host)가 든 주소는
     * 실제 접속 대상을 헷갈리게 하므로 받지 않습니다.
     * <p>
     * 지금은 원문 주소를 보여 주기만 합니다. 서버가 이 주소에 직접 접속하게 되면(링크 가져오기 크롤링) 사설 · 루프백 주소를
     * 막는 SSRF 검증을 그쪽에 따로 둡니다.
     */
    private static String webUrlOrNull(String url) {
        if (url == null || url.isBlank()) {
            return null;
        }
        String trimmed = url.strip();
        if (trimmed.length() > MAX_URL_LENGTH) {
            return null;
        }
        try {
            URI uri = new URI(trimmed);
            String scheme = uri.getScheme();
            if (scheme == null || !WEB_SCHEMES.contains(scheme.toLowerCase(Locale.ROOT))) {
                return null;
            }
            if (uri.getHost() == null || uri.getHost().isBlank() || uri.getRawUserInfo() != null) {
                return null;
            }
            return trimmed;
        } catch (URISyntaxException e) {
            return null;
        }
    }
}
