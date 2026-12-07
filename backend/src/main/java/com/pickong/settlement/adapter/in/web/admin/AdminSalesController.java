package com.pickong.settlement.adapter.in.web.admin;

import com.pickong.common.security.AdminPrincipal;
import com.pickong.common.security.CurrentAdmin;
import com.pickong.settlement.application.port.in.AdminSalesUseCase;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin/sales")
public class AdminSalesController {
    private final AdminSalesUseCase sales;

    public AdminSalesController(AdminSalesUseCase sales) {
        this.sales = sales;
    }

    @GetMapping("/report")
    public SalesHttp.Report report(@CurrentAdmin AdminPrincipal admin, @RequestParam LocalDate from, @RequestParam LocalDate to) {
        return SalesHttp.report(sales.report(admin.adminId(), from, to));
    }

    @GetMapping("/ledger")
    public SalesHttp.LedgerPage ledger(@CurrentAdmin AdminPrincipal admin, @RequestParam LocalDate from, @RequestParam LocalDate to,
            @RequestParam(defaultValue = "") String type, @RequestParam(defaultValue = "0") int page) {
        return SalesHttp.ledger(sales.ledger(admin.adminId(), from, to, type, page), page);
    }

    @GetMapping("/collections")
    public SalesHttp.GroupPage<SalesHttp.CollectionSales> collections(@CurrentAdmin AdminPrincipal admin, @RequestParam LocalDate from,
            @RequestParam LocalDate to, @RequestParam(defaultValue = "0") int page) {
        return SalesHttp.collections(sales.collections(admin.adminId(), from, to, page), page);
    }

    @GetMapping("/sellers")
    public SalesHttp.GroupPage<SalesHttp.SellerSales> sellers(@CurrentAdmin AdminPrincipal admin, @RequestParam LocalDate from,
            @RequestParam LocalDate to, @RequestParam(defaultValue = "0") int page) {
        return SalesHttp.sellers(sales.sellers(admin.adminId(), from, to, page), page);
    }

    @GetMapping("/monthly")
    public SalesHttp.Statement monthly(@CurrentAdmin AdminPrincipal admin, @RequestParam int year) {
        return SalesHttp.statement(sales.statement(admin.adminId(), year));
    }

    @GetMapping(value = "/ledger.csv", produces = "text/csv")
    public ResponseEntity<byte[]> ledgerCsv(@CurrentAdmin AdminPrincipal admin, @RequestParam LocalDate from, @RequestParam LocalDate to) {
        return csv("sales-ledger-" + from + "_" + to + ".csv", sales.ledgerCsv(admin.adminId(), from, to));
    }

    @GetMapping(value = "/monthly.csv", produces = "text/csv")
    public ResponseEntity<byte[]> monthlyCsv(@CurrentAdmin AdminPrincipal admin, @RequestParam int year) {
        return csv("sales-monthly-" + year + ".csv", sales.statementCsv(admin.adminId(), year));
    }

    private static ResponseEntity<byte[]> csv(String filename, String body) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(filename).build().toString())
                .body(body.getBytes(StandardCharsets.UTF_8));
    }
}
