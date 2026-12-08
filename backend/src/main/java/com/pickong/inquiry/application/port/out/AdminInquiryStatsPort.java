package com.pickong.inquiry.application.port.out;

import com.pickong.inquiry.domain.vo.InquiryStatus;
import com.pickong.inquiry.domain.vo.InquiryType;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

/** VOC 분석 집계. 처리한 관리자 이름을 위해 admins를 JOIN해 읽음 */
public interface AdminInquiryStatsPort {

    /** from 이상 to 미만에 접수된 문의를 날짜, 유형, 상태, 처리 관리자별로 센 값. 한 번의 쿼리로 읽음 */
    List<Bucket> buckets(OffsetDateTime from, OffsetDateTime to);

    /** from 이상 to 미만에 접수된 문의를 유형별로 센 값. 문의가 없는 유형은 들어 있지 않음 */
    Map<InquiryType, Long> countsByType(OffsetDateTime from, OffsetDateTime to);

    /** from 이상 to 미만에 접수된 문의의 회원 수. 취소한 문의도 셈 */
    Members members(OffsetDateTime from, OffsetDateTime to);

    /** 지금 접수 중인 문의. staleBefore 이전에 접수된 것은 밀린 문의로 셈 */
    Pending pending(OffsetDateTime staleBefore);

    /** date는 한국 시간 기준 접수일. resolveSeconds는 처리 완료 문의의 (처리 - 접수) 초 합 */
    record Bucket(LocalDate date, int weekday, int hour, InquiryType type, InquiryStatus status, String adminName,
                  long count, double resolveSeconds, double durationSeconds) {
    }

    /** inquirers는 문의한 서로 다른 회원 수, repeat는 그중 두 번 이상 문의한 회원 수 */
    record Members(long inquirers, long repeat) {
    }

    /** oldest는 접수 중인 문의가 없으면 null */
    record Pending(OffsetDateTime oldest, long stale) {
    }
}
