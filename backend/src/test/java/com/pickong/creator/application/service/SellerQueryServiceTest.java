package com.pickong.creator.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.pickong.creator.application.port.out.CreatorQualificationPersistencePort;
import com.pickong.creator.domain.model.Creator;
import com.pickong.creator.domain.model.CreatorGrade;
import com.pickong.creator.domain.vo.CreatorStatus;
import com.pickong.user.application.port.in.UserStatusUseCase;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@ExtendWith(MockitoExtension.class)
class SellerQueryServiceTest {

    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-04T09:00:00+09:00");
    private static final long USER_ID = 3L;

    @Mock UserStatusUseCase users;
    @Mock CreatorQualificationPersistencePort qualifications;

    private SellerQueryService service() {
        return new SellerQueryService(users, qualifications);
    }

    @Test
    void keepsTheMandatoryLockAndReturnsNoFeeWithoutACreator() throws Exception {
        Method method = SellerQueryService.class.getMethod("lockEligibility", long.class);
        Transactional transactional = method.getAnnotation(Transactional.class);
        assertThat(transactional.propagation()).isEqualTo(Propagation.MANDATORY);

        given(users.isActiveForUpdate(USER_ID)).willReturn(false);
        given(qualifications.findByUserIdForUpdate(USER_ID)).willReturn(Optional.empty());

        var eligibility = service().lockEligibility(USER_ID);

        assertThat(eligibility.creatorId()).isNull();
        assertThat(eligibility.gradeId()).isNull();
        assertThat(eligibility.feeRate()).isNull();
        assertThat(eligibility.canSell()).isFalse();
        InOrder order = inOrder(users, qualifications);
        order.verify(users).isActiveForUpdate(USER_ID);
        order.verify(qualifications).findByUserIdForUpdate(USER_ID);
        verify(qualifications, never()).findGrade(org.mockito.ArgumentMatchers.anyLong());
    }

    @Test
    void approvedCreatorWithoutAGradeCanStillSellAndHasNoFee() {
        given(users.isActiveForUpdate(USER_ID)).willReturn(true);
        given(qualifications.findByUserIdForUpdate(USER_ID)).willReturn(Optional.of(creator(null)));

        var eligibility = service().lockEligibility(USER_ID);

        assertThat(eligibility.canSell()).isTrue();
        assertThat(eligibility.creatorId()).isEqualTo(31L);
        assertThat(eligibility.gradeId()).isNull();
        assertThat(eligibility.feeRate()).isNull();
    }

    @Test
    void returnsTheStoredGradeFee() {
        given(users.isActiveForUpdate(USER_ID)).willReturn(true);
        given(qualifications.findByUserIdForUpdate(USER_ID)).willReturn(Optional.of(creator(4L)));
        given(qualifications.findGrade(4L)).willReturn(Optional.of(
                CreatorGrade.restore(4L, "기본", new BigDecimal("0.30"), NOW)));

        var eligibility = service().lockEligibility(USER_ID);

        assertThat(eligibility.gradeId()).isEqualTo(4L);
        assertThat(eligibility.feeRate()).isEqualByComparingTo("0.30");
        assertThat(eligibility.canSell()).isTrue();
    }

    @Test
    void returnsNoFeeWhenTheGradeRowIsMissing() {
        given(users.isActiveForUpdate(USER_ID)).willReturn(true);
        given(qualifications.findByUserIdForUpdate(USER_ID)).willReturn(Optional.of(creator(4L)));
        given(qualifications.findGrade(4L)).willReturn(Optional.empty());

        var eligibility = service().lockEligibility(USER_ID);

        assertThat(eligibility.gradeId()).isEqualTo(4L);
        assertThat(eligibility.feeRate()).isNull();
        assertThat(eligibility.canSell()).isTrue();
    }

    private static Creator creator(Long gradeId) {
        return Creator.restore(31L, USER_ID, 9L, gradeId, CreatorStatus.APPROVED, NOW, null, NOW, NOW);
    }
}
