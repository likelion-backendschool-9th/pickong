package com.pickong.feed;

import com.pickong.common.error.BusinessException;
import com.pickong.feed.application.port.in.FeedAccessQueryUseCase;
import com.pickong.feed.domain.FeedErrorCode;

/**
 * 컨트롤러 단위 테스트용 FeedAccessQueryUseCase (#200)
 * 경로의 공개 id를 "00000000-0000-0000-0000-000000000123" 모양으로 쓰면 끝자리 숫자(123)를 내부 id로 돌려줌
 * 그 밖의 값은 실제와 같이 404 FEED_NOT_FOUND
 */
public class TestFeedAccess implements FeedAccessQueryUseCase {

    private static final String PREFIX = "00000000-0000-0000-0000-";

    /** 내부 id → 테스트 경로에 넣을 공개 id */
    public static String publicId(long feedId) {
        return PREFIX + String.format("%012d", feedId);
    }

    @Override
    public Long idOf(String publicId) {
        if (publicId == null || !publicId.startsWith(PREFIX)) {
            throw new BusinessException(FeedErrorCode.FEED_NOT_FOUND);
        }
        return Long.parseLong(publicId.substring(PREFIX.length()));
    }

    @Override
    public java.util.Optional<Long> findIdOf(String publicId) {
        if (publicId == null || !publicId.startsWith(PREFIX)) {
            return java.util.Optional.empty();
        }
        return java.util.Optional.of(Long.parseLong(publicId.substring(PREFIX.length())));
    }

    @Override
    public boolean isReadableBy(Long feedId, Long viewerId) {
        throw new UnsupportedOperationException("컨트롤러 테스트에서는 쓰지 않음");
    }
}
