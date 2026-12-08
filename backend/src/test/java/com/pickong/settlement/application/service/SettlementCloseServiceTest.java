package com.pickong.settlement.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.pickong.admin.application.port.in.AdminActionLogUseCase;
import com.pickong.admin.application.port.in.AdminFinancialAccessUseCase;
import com.pickong.collection.application.port.in.PurchaseSettlementUseCase;
import com.pickong.common.error.BusinessException;
import com.pickong.settlement.application.port.out.SettlementPersistencePort;
import com.pickong.settlement.domain.SettlementErrorCode;
import com.pickong.user.application.port.in.UserQueryUseCase;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;

class SettlementCloseServiceTest {
    private final SettlementPersistencePort settlements = mock(SettlementPersistencePort.class);
    private final PurchaseSettlementUseCase purchases = mock(PurchaseSettlementUseCase.class);
    private final AdminFinancialAccessUseCase admins = mock(AdminFinancialAccessUseCase.class);
    private final UserQueryUseCase users = mock(UserQueryUseCase.class);

    @Test
    void missingConfiguredZonePreventsClosing() {
        when(admins.lockSettlementCloseAccess(1)).thenReturn(true);
        assertThatThrownBy(() -> service("", "2026-12-01T00:00:00Z").close(1, "seller", YearMonth.of(2026, 11)))
                .isInstanceOfSatisfying(BusinessException.class,
                        exception -> assertThat(exception.getErrorCode()).isEqualTo(SettlementErrorCode.SETTLEMENT_ZONE_REQUIRED));
        verifyNoInteractions(settlements, purchases);
    }

    @Test
    void usesTheConfiguredZoneAtTheFirstInstantOfTheNextMonth() {
        when(admins.lockSettlementCloseAccess(1)).thenReturn(true);
        when(users.findIdByUsername("seller")).thenReturn(2L);
        var target = YearMonth.of(2026, 11);
        assertThatThrownBy(() -> service("Asia/Seoul", "2026-11-30T14:59:59Z").close(1, "seller", target))
                .isInstanceOfSatisfying(BusinessException.class,
                        exception -> assertThat(exception.getErrorCode()).isEqualTo(SettlementErrorCode.SETTLEMENT_PERIOD_OPEN));

        when(purchases.lockEligibleSales(2, OffsetDateTime.parse("2026-12-01T00:00:00+09:00")))
                .thenReturn(List.of(new PurchaseSettlementUseCase.Sale(3, 50_000, 2500)));
        assertThat(service("Asia/Seoul", "2026-11-30T15:00:00Z").close(1, "seller", target)).isEmpty();
        org.mockito.Mockito.verify(purchases).lockEligibleSales(2, OffsetDateTime.parse("2026-12-01T00:00:00+09:00"));
    }

    private SettlementCloseService service(String zone, String timestamp) {
        return new SettlementCloseService(settlements, purchases, users, admins, mock(AdminActionLogUseCase.class),
                Clock.fixed(Instant.parse(timestamp), ZoneOffset.UTC), zone);
    }
}
