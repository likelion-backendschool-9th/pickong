package com.pickong.payment.adapter.in.web;

import com.pickong.common.security.CurrentUser;
import com.pickong.common.security.LoginUser;
import com.pickong.payment.adapter.in.web.request.ConfirmPaymentRequest;
import com.pickong.payment.adapter.in.web.request.PreparePaymentRequest;
import com.pickong.payment.adapter.in.web.response.PaymentResponse;
import com.pickong.payment.application.port.in.PaymentQueryUseCase;
import com.pickong.payment.application.port.in.PaymentUseCase;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PaymentController {
    private final PaymentUseCase payments;
    private final PaymentQueryUseCase queries;

    public PaymentController(PaymentUseCase payments, PaymentQueryUseCase queries) {
        this.payments = payments;
        this.queries = queries;
    }

    @PostMapping("/payments/prepare")
    public PaymentResponse prepare(@CurrentUser LoginUser user, @Valid @RequestBody PreparePaymentRequest request) {
        return PaymentResponse.from(payments.prepare(user.userId(), request.purpose(), request.targetId()));
    }

    @PostMapping("/payments/confirm")
    public PaymentResponse confirm(@CurrentUser LoginUser user, @Valid @RequestBody ConfirmPaymentRequest request) {
        return PaymentResponse.from(payments.confirm(user.userId(), request.orderId(), request.paymentKey(),
                request.amount()));
    }

    @GetMapping("/me/payments")
    public List<PaymentResponse> mine(@CurrentUser LoginUser user) {
        return queries.myPayments(user.userId()).stream().map(PaymentResponse::from).toList();
    }
}
