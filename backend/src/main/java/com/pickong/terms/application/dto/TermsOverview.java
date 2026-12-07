package com.pickong.terms.application.dto;

import com.pickong.terms.domain.vo.TermsType;
import java.time.OffsetDateTime;
import java.util.List;

/** 관리자 약관 현황. validAgreed는 TermsHistory와 같은 유효 규칙 */
public record TermsOverview(OffsetDateTime generatedAt, long members, List<Type> types) {

    public record Type(TermsType type, List<Version> versions, long validAgreed) {
    }

    /** agreed는 이 버전에 지금 동의한 회원 수. 이력 표에만 씀 */
    public record Version(String version, String title, OffsetDateTime effectiveAt, boolean required,
            boolean requiresReconsent, String contentUrl, long agreed) {
    }
}
