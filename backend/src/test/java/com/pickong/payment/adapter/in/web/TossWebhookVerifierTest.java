package com.pickong.payment.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.payment.adapter.out.external.pg.TossPaymentProperties;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;

class TossWebhookVerifierTest {
    private static final String SECRET = "whsec_unit_fixture";
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-04T03:00:00Z"), ZoneOffset.UTC);
    private static final byte[] BODY = "{\"eventType\":\"PAYMENT_STATUS_CHANGED\"}".getBytes(StandardCharsets.UTF_8);

    @Test
    void acceptsOneMatchingSignatureAndRejectsTampering() throws Exception {
        String time = "2026-12-04T12:00:00+09:00";
        TossWebhookVerifier verifier = verifier(SECRET);
        String signature = "v1:not-the-signature," + sign(BODY, time);

        assertThat(verifier.verify(BODY, time, signature)).isTrue();
        assertThat(verifier.verify(BODY, time, "v1:not-the-signature")).isFalse();
        assertThat(verifier.verify("{\"eventType\":\"TAMPERED\"}".getBytes(StandardCharsets.UTF_8), time, sign(BODY, time))).isFalse();
        assertThat(verifier.verify(BODY, time, null)).isFalse();
        assertThat(verifier.verify(BODY, "2026-12-04T11:00:00+09:00", sign(BODY, "2026-12-04T11:00:00+09:00"))).isFalse();
    }

    @Test
    void rejectsAMissingSecurityKeyWithoutEchoingIt() {
        TossWebhookVerifier verifier = verifier("");
        assertThat(verifier.verify(BODY, "2026-12-04T12:00:00+09:00", "v1:aaaa")).isFalse();
    }

    private static TossWebhookVerifier verifier(String secret) {
        return new TossWebhookVerifier(new TossPaymentProperties("", secret, "https://api.tosspayments.com"), CLOCK);
    }

    private static String sign(byte[] body, String time) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        mac.update(body);
        mac.update((byte) ':');
        mac.update(time.getBytes(StandardCharsets.UTF_8));
        return "v1:" + Base64.getEncoder().encodeToString(mac.doFinal());
    }
}
