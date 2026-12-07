package com.pickong.payment.adapter.in.web;

import com.pickong.payment.application.port.in.PaymentRecoveryUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/** 서명된 웹훅만 받고, 본문으로 구매 권한을 만들지 않습니다. 성공은 본문 없는 200입니다. */
@RestController
public class TossWebhookController {
    private static final Logger log = LoggerFactory.getLogger(TossWebhookController.class);

    private final TossWebhookVerifier verifier;
    private final PaymentRecoveryUseCase recovery;

    public TossWebhookController(TossWebhookVerifier verifier, PaymentRecoveryUseCase recovery) {
        this.verifier = verifier;
        this.recovery = recovery;
    }

    @PostMapping("/payments/toss/webhook")
    public ResponseEntity<Void> receive(@RequestBody byte[] rawBody,
            @RequestHeader(value = "tosspayments-webhook-transmission-time", required = false) String transmissionTime,
            @RequestHeader(value = "tosspayments-webhook-signature", required = false) String signature) {
        if (!verifier.verify(rawBody, transmissionTime, signature)) {
            return ResponseEntity.status(401).build();
        }
        try {
            recovery.acceptWebhook(rawBody);
        } catch (RuntimeException exception) {
            log.warn("웹훅 반영에 실패했습니다. type={}", exception.getClass().getSimpleName());
            return ResponseEntity.status(500).build();
        }
        return ResponseEntity.ok().build();
    }
}
