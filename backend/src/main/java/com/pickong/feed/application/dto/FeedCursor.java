package com.pickong.feed.application.dto;

import com.pickong.common.error.BusinessException;
import com.pickong.feed.domain.FeedErrorCode;
import com.pickong.feed.domain.model.Feed;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.UUID;

/**
 * 게시물 목록의 다음 페이지 위치 (#200)
 * 목록은 (작성 시각, 공개 id)가 큰 것부터 읽고, 다음 페이지는 이 값보다 "앞선" 글부터 읽음
 * 숫자 id를 쓰면 번호 차이로 볼 수 없는 글의 개수와 전체 게시물 수가 드러나서, 그 글에 이미 보이는 값(작성 시각 · 공개 id)만 담음
 * 밖으로는 알아보기 어려운 문자열(base64url)로 내보냄. 형식이 틀리면 400 INVALID_CURSOR
 *
 * @param createdAt 마지막으로 받은 글의 작성 시각 (DB와 같은 마이크로초 단위)
 * @param publicId  마지막으로 받은 글의 공개 id. 작성 시각이 같은 글끼리 순서를 정함
 */
public record FeedCursor(OffsetDateTime createdAt, UUID publicId) implements PageCursor {

    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder DECODER = Base64.getUrlDecoder();
    private static final String SEPARATOR = "_";

    /** 이 글 다음부터 읽는 cursor */
    public static FeedCursor after(Feed feed) {
        return new FeedCursor(feed.getCreatedAt(), feed.getPublicId());
    }

    /** "마이크로초_공개id"를 base64url로 */
    @Override
    public String encode() {
        Instant instant = createdAt.toInstant();
        long micros = Math.addExact(Math.multiplyExact(instant.getEpochSecond(), 1_000_000L), instant.getNano() / 1_000);
        return ENCODER.encodeToString((micros + SEPARATOR + publicId).getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 요청의 cursor 문자열 → 위치. 없거나 빈 값이면 첫 페이지(null)
     * 1. base64url 풀기 → 2. "마이크로초_공개id" 나누기 → 3. 숫자 · UUID 형식 확인. 어느 단계든 틀리면 400
     */
    public static FeedCursor decode(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            String text = new String(DECODER.decode(raw), StandardCharsets.UTF_8);
            int at = text.indexOf(SEPARATOR);
            if (at <= 0) {
                throw new IllegalArgumentException("구분자 없음");
            }
            long micros = Long.parseLong(text.substring(0, at));
            UUID publicId = UUID.fromString(text.substring(at + 1));
            Instant instant = Instant.ofEpochSecond(Math.floorDiv(micros, 1_000_000L), Math.floorMod(micros, 1_000_000L) * 1_000L);
            return new FeedCursor(OffsetDateTime.ofInstant(instant, ZoneOffset.UTC), publicId);
        } catch (IllegalArgumentException | ArithmeticException | java.time.DateTimeException e) {
            throw new BusinessException(FeedErrorCode.INVALID_CURSOR);
        }
    }
}
