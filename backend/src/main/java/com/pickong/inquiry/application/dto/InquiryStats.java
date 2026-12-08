package com.pickong.inquiry.application.dto;

import com.pickong.inquiry.domain.vo.InquiryType;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

/**
 * 관리자 VOC 분석. 계약은 common_blueprint의 회원 문의 절을 따름.
 * total은 byType의 count 합, status 합, daily 합과 같고 문의 내용은 담지 않음
 */
public record InquiryStats(int days, LocalDate from, LocalDate to, OffsetDateTime generatedAt, long total,
                           long previousTotal, List<TypeStat> byType, List<DailyCount> daily, StatusCount status,
                           Double avgResolveMinutes, OffsetDateTime oldestPendingAt, long staleCount,
                           List<AdminCount> byAdmin, MemberCount members, ResolveTimes resolveTimes,
                           List<List<Long>> heatmap) {

    public record ResolveTimes(long within1h, long within1d, long within3d, long over3d) {
    }

    /**
     * 유형별 상세. count = resolved + pending + cancelled이고 previousCount는 앞 기간의 같은 유형 접수 수.
     * avgResolveMinutes는 이 유형의 처리 완료 문의 평균이고 없으면 null
     */
    public record TypeStat(InquiryType type, long count, long previousCount, long resolved, long pending,
                           long cancelled, Double avgResolveMinutes) {
    }

    /** 문의한 서로 다른 회원 수와 그중 두 번 이상 문의한 회원 수. 취소한 문의도 셈, 회원 식별 정보는 없음 */
    public record MemberCount(long inquirers, long repeat) {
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
