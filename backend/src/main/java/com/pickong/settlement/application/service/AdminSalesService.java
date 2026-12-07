package com.pickong.settlement.application.service;

import static com.pickong.common.error.CommonErrorCode.FORBIDDEN;
import static com.pickong.common.error.CommonErrorCode.INVALID_INPUT;

import com.pickong.admin.application.dto.AdminActionLogEntry;
import com.pickong.admin.application.port.in.AdminActionLogUseCase;
import com.pickong.admin.application.port.in.AdminFinancialAccessUseCase;
import com.pickong.collection.application.dto.CollectionSalesRow;
import com.pickong.collection.application.dto.SalesAmounts;
import com.pickong.collection.application.dto.SalesLedgerLine;
import com.pickong.collection.application.dto.SalesSlice;
import com.pickong.collection.application.dto.SellerSalesRow;
import com.pickong.collection.application.port.in.SalesQueryUseCase;
import com.pickong.common.error.BusinessException;
import com.pickong.settlement.application.SalesCsv;
import com.pickong.settlement.application.dto.AdminSalesGroupPage;
import com.pickong.settlement.application.dto.AdminSalesReport;
import com.pickong.settlement.application.dto.AdminSalesStatement;
import com.pickong.settlement.application.port.in.AdminSalesUseCase;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminSalesService implements AdminSalesUseCase {
    static final int PAGE_SIZE = 20;
    private static final int MAX_PAGE = 10_000;
    private static final int MAX_DAYS = 366;
    private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");

    private final SalesQueryUseCase sales;
    private final AdminFinancialAccessUseCase admins;
    private final AdminActionLogUseCase logs;
    private final Clock clock;

    public AdminSalesService(SalesQueryUseCase sales, AdminFinancialAccessUseCase admins, AdminActionLogUseCase logs,
            Clock clock) {
        this.sales = sales;
        this.admins = admins;
        this.logs = logs;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public AdminSalesReport report(long adminId, LocalDate from, LocalDate to) {
        requireSuperAdmin(adminId);
        requirePeriod(from, to);
        var daily = sales.daily(from, to);
        int length = (int) ChronoUnit.DAYS.between(from, to) + 1;
        LocalDate previousTo = from.minusDays(1);
        return new AdminSalesReport(from, to, now(), SalesAmounts.sum(daily.stream().map(day -> day.amounts()).toList()),
                sales.amounts(previousTo.minusDays(length - 1L), previousTo), daily,
                sales.collections(from, to, 10, 0).items(), sales.sellers(from, to, 10, 0).items(), sales.issues());
    }

    @Override
    @Transactional(readOnly = true)
    public SalesSlice<SalesLedgerLine> ledger(long adminId, LocalDate from, LocalDate to, String type, int page) {
        requireSuperAdmin(adminId);
        requirePeriod(from, to);
        return sales.ledger(from, to, requireType(type), PAGE_SIZE, offset(page));
    }

    @Override
    @Transactional(readOnly = true)
    public AdminSalesGroupPage<CollectionSalesRow> collections(long adminId, LocalDate from, LocalDate to, int page) {
        requireSuperAdmin(adminId);
        requirePeriod(from, to);
        return new AdminSalesGroupPage<>(sales.collections(from, to, PAGE_SIZE, offset(page)), sales.amounts(from, to));
    }

    @Override
    @Transactional(readOnly = true)
    public AdminSalesGroupPage<SellerSalesRow> sellers(long adminId, LocalDate from, LocalDate to, int page) {
        requireSuperAdmin(adminId);
        requirePeriod(from, to);
        return new AdminSalesGroupPage<>(sales.sellers(from, to, PAGE_SIZE, offset(page)), sales.amounts(from, to));
    }

    @Override
    @Transactional(readOnly = true)
    public AdminSalesStatement statement(long adminId, int year) {
        requireSuperAdmin(adminId);
        return statementOf(year);
    }

    @Override
    @Transactional
    public String ledgerCsv(long adminId, LocalDate from, LocalDate to) {
        requireSuperAdmin(adminId);
        requirePeriod(from, to);
        String body = SalesCsv.ledger(sales.ledger(from, to, "", Integer.MAX_VALUE, 0).items());
        logs.record(new AdminActionLogEntry(adminId, "DOWNLOAD_SALES_LEDGER", null, null, null,
                "from=" + from + "&to=" + to, null, now()));
        return body;
    }

    @Override
    @Transactional
    public String statementCsv(long adminId, int year) {
        requireSuperAdmin(adminId);
        AdminSalesStatement statement = statementOf(year);
        String body = SalesCsv.statement(statement);
        logs.record(new AdminActionLogEntry(adminId, "DOWNLOAD_SALES_MONTHLY", null, null, null,
                "year=" + year, null, now()));
        return body;
    }

    private AdminSalesStatement statementOf(int year) {
        LocalDate today = today();
        if (year < 2000 || year > today.getYear()) {
            throw new BusinessException(INVALID_INPUT);
        }
        int lastMonth = year == today.getYear() ? today.getMonthValue() : 12;
        YearMonth current = YearMonth.from(today);
        List<SalesAmounts> amounts = sales.months(year, lastMonth);
        List<AdminSalesStatement.Month> months = new ArrayList<>();
        for (int index = 0; index < amounts.size(); index++) {
            YearMonth month = YearMonth.of(year, index + 1);
            months.add(new AdminSalesStatement.Month(month.toString(), month.isBefore(current), amounts.get(index)));
        }
        return new AdminSalesStatement(year, now(), List.copyOf(months),
                SalesAmounts.sum(months.stream().map(AdminSalesStatement.Month::amounts).toList()));
    }

    private void requireSuperAdmin(long adminId) {
        if (!admins.isActiveSuperAdmin(adminId)) {
            throw new BusinessException(FORBIDDEN);
        }
    }

    private static void requirePeriod(LocalDate from, LocalDate to) {
        if (from == null || to == null || from.isAfter(to) || ChronoUnit.DAYS.between(from, to) + 1 > MAX_DAYS) {
            throw new BusinessException(INVALID_INPUT);
        }
    }

    private static String requireType(String type) {
        String value = type == null ? "" : type;
        if (!value.isEmpty() && !"SALE".equals(value) && !"REFUND".equals(value)) {
            throw new BusinessException(INVALID_INPUT);
        }
        return value;
    }

    private static int offset(int page) {
        if (page < 0 || page > MAX_PAGE) {
            throw new BusinessException(INVALID_INPUT);
        }
        return page * PAGE_SIZE;
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock);
    }

    private LocalDate today() {
        return now().atZoneSameInstant(KOREA).toLocalDate();
    }
}
