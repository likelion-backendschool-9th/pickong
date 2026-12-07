package com.pickong.settlement.application.dto;

import com.pickong.collection.application.dto.SalesAmounts;
import com.pickong.creator.application.port.in.PayoutAccountUseCase.PayoutAccountView;
import com.pickong.settlement.domain.vo.SettlementStatus;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

public final class SettlementRead {
    private SettlementRead() {}

    public static final int PAGE_SIZE = 25;

    public static int offset(int page) {
        if (page < 0 || page > 10_000) throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        return page * PAGE_SIZE;
    }

    public record Page<T>(List<T> items, boolean hasNext) {
        public static <T> Page<T> of(List<T> items) {
            return new Page<>(items.stream().limit(PAGE_SIZE).toList(), items.size() > PAGE_SIZE);
        }
    }

    public record Creator(String id, String username, String nickname, String profileImageUrl) {}
    public record Warnings(boolean suspended, OffsetDateTime accountChangedAt, int pendingRefunds) {}
    public record Entry(String id, OffsetDateTime requestedAt, LocalDate periodFrom, LocalDate periodTo,
            long salesCount, long salesAmount, long fee, long preTaxAmount, SettlementStatus status,
            OffsetDateTime paidAt, String holdReason, boolean releasable, Creator creator, Warnings warnings) {}
    public record Sale(String id, String collectionId, String collectionTitle, OffsetDateTime soldAt,
            int amount, int fee, int net, boolean refunded, String refundStatus, String settlementId, String settlementStatus) {}
    public record Event(String id, OffsetDateTime at, String actor, String action, String fromStatus, String toStatus, String note) {}
    public record Detail(@JsonUnwrapped Entry entry, PayoutAccountView account, boolean accountUnavailable,
            Page<Sale> sales, Page<Event> events) {}
    public record Accrual(Creator creator, long minAmount, long salesCount, long salesAmount, long fee, long share,
            long pendingShare, boolean eligible) {}
    public record SalesPeriod(LocalDate from, LocalDate to, @JsonUnwrapped SalesAmounts amounts) {}
    public record MemberSummary(long totalSales, long unsettled, long scheduled, long paidTotal, java.math.BigDecimal feeRate) {}
    public record MemberSale(String collectionId, String collectionTitle, OffsetDateTime soldAt,
            int amount, int fee, int net, boolean refunded, String refundStatus, String settlementStatus) {
        public static MemberSale from(Sale sale) {
            return new MemberSale(sale.collectionId(), sale.collectionTitle(), sale.soldAt(), sale.amount(), sale.fee(),
                    sale.net(), sale.refunded(), sale.refundStatus(), sale.settlementStatus());
        }
    }
    public record MemberEntry(OffsetDateTime requestedAt, LocalDate periodFrom, LocalDate periodTo,
            long salesCount, long salesAmount, long fee, long preTaxAmount, SettlementStatus status, OffsetDateTime paidAt) {
        public static MemberEntry from(Entry entry) {
            return new MemberEntry(entry.requestedAt(), entry.periodFrom(), entry.periodTo(), entry.salesCount(),
                    entry.salesAmount(), entry.fee(), entry.preTaxAmount(), entry.status(), entry.paidAt());
        }
    }
    public record MemberEarnings(MemberSummary summary, Accrual payout, Page<MemberSale> sales, Page<MemberEntry> settlements) {}
    public record SellerSales(List<SalesPeriod> rows, SalesAmounts total, boolean hasNext, Page<Sale> sales) {}
}
