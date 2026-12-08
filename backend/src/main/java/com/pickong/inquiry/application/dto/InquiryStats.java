package com.pickong.inquiry.application.dto;

import com.pickong.inquiry.domain.vo.InquiryType;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

/**
 * 관리자 VOC 분석. 계약은 common_blueprint의 회원 문의 절을 따름.
 * total은 byType 합, status 합, daily 합과 같고 문의 내용은 담지 않음
 */
public record InquiryStats(int days, LocalDate from, LocalDate to, OffsetDateTime generatedAt, long total,
                           long previousTotal, List<TypeCount> byType, List<DailyCount> daily, StatusCount status,
                           Double avgResolveMinutes, OffsetDateTime oldestPendingAt, long staleCount,
                           List<AdminCount> byAdmin) {

    public record TypeCount(InquiryType type, long count) {
    }

    /** 문의가 없는 유형은 byType 맵에 넣지 않음 */
    public record DailyCount(LocalDate date, Map<InquiryType, Long> byType) {
    }

    public record StatusCount(long pending, long resolved, long cancelled) {
    }

    /** 처리한 관리자를 찾을 수 없으면 adminName은 null */
    public record AdminCount(String adminName, long resolved) {
    }
}
