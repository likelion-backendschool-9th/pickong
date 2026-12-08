package com.pickong.creator.domain.model;

import static com.pickong.creator.domain.CreatorDomainException.Reason.INVALID_FEE_RATE;
import static com.pickong.creator.domain.CreatorDomainException.Reason.INVALID_SNAPSHOT;

import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.creator.domain.CreatorDomainException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import lombok.Getter;

/** 크리에이터 등급과 0~1 사이의 수수료 비율. */
@Getter
public final class CreatorGrade {

    public static final String DEFAULT_NAME = "일반";
    private static final int NAME_MAX = 255;
    private static final int FEE_RATE_SCALE = 2;

    private final Long id;
    private final String name;
    private final BigDecimal feeRate;
    private final OffsetDateTime createdAt;

    private CreatorGrade(Long id, String name, BigDecimal feeRate, OffsetDateTime createdAt) {
        if (name == null || name.codePoints().allMatch(point ->
                Character.isWhitespace(point) || Character.isSpaceChar(point) || point == 0x85)
                || name.codePointCount(0, name.length()) > NAME_MAX || createdAt == null) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        if (feeRate == null || feeRate.signum() < 0 || feeRate.compareTo(BigDecimal.ONE) > 0
                || feeRate.stripTrailingZeros().scale() > FEE_RATE_SCALE) {
            throw new CreatorDomainException(INVALID_FEE_RATE, "수수료율은 0~1 사이의 소수 둘째 자리까지 입력해 주세요.");
        }
        this.id = id;
        this.name = name;
        this.feeRate = feeRate.setScale(FEE_RATE_SCALE, RoundingMode.UNNECESSARY);
        this.createdAt = createdAt;
    }

    public static CreatorGrade create(String name, BigDecimal feeRate, OffsetDateTime now) {
        return new CreatorGrade(null, name, feeRate, now);
    }

    public static CreatorGrade restore(Long id, String name, BigDecimal feeRate, OffsetDateTime createdAt) {
        if (id == null || id <= 0) {
            throw new CreatorDomainException(INVALID_SNAPSHOT, "저장된 크리에이터 등급의 식별자가 필요합니다.");
        }
        return new CreatorGrade(id, name, feeRate, createdAt);
    }

    /** 이름과 생성 시각은 유지하고 수수료율만 바꿉니다. */
    public CreatorGrade changeFeeRate(BigDecimal feeRate) {
        if (id == null) {
            throw new CreatorDomainException(INVALID_SNAPSHOT, "저장된 크리에이터 등급의 식별자가 필요합니다.");
        }
        return new CreatorGrade(id, name, feeRate, createdAt);
    }
}
