package com.pickong.media.domain.model;

import com.pickong.common.error.BusinessException;
import com.pickong.media.domain.MediaErrorCode;
import java.time.Duration;

/**
 * 한 회원이 업로드 주소를 발급받을 수 있는 횟수 (#354). 대량 발급으로 사진 기록과 저장소가 늘어나는 것을 막음
 * 기준: 최근 10분에 30번, 최근 24시간에 200번. 게시물 한 개의 사진은 최대 10장이라 보통 사용에는 닿지 않음
 * 사진 기록(media_files)이 아니라 발급 이력(media_upload_issues)을 셈. 사진 기록을 세면 발급 직후 지우는 것으로 제한을 피할 수 있음
 */
public enum UploadLimit {
    SHORT(Duration.ofMinutes(10), 30),
    DAILY(Duration.ofHours(24), 200);

    private final Duration window;
    private final int maxCount;

    UploadLimit(Duration window, int maxCount) {
        this.window = window;
        this.maxCount = maxCount;
    }

    public Duration window() {
        return window;
    }

    /** issuedCount: 이 기간에 이미 발급한 횟수. 상한에 닿았으면 새 발급을 막음 */
    public void ensureAllows(long issuedCount) {
        if (issuedCount >= maxCount) {
            throw new BusinessException(MediaErrorCode.UPLOAD_LIMIT_EXCEEDED);
        }
    }
}
