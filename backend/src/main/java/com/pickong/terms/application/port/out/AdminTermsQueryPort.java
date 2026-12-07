package com.pickong.terms.application.port.out;

import com.pickong.terms.domain.vo.TermsType;
import java.time.OffsetDateTime;
import java.util.List;

public interface AdminTermsQueryPort {

    long members();

    /** 시행일 순. 아직 시행 전인 버전도 포함 */
    List<VersionCount> versions();

    /** 이미 시행된 재동의 필요 버전 기준으로 유효한 동의가 있는 회원 수 */
    List<ValidCount> validAgreed(OffsetDateTime now);

    record VersionCount(long id, TermsType type, String version, String title, OffsetDateTime effectiveAt,
            boolean required, boolean requiresReconsent, String contentUrl, long agreed) {
    }

    record ValidCount(TermsType type, long count) {
    }
}
