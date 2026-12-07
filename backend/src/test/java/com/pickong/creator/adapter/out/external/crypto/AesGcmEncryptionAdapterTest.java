package com.pickong.creator.adapter.out.external.crypto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pickong.common.error.BusinessException;
import com.pickong.creator.application.port.out.EncryptionPort;
import com.pickong.creator.domain.CreatorErrorCode;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class AesGcmEncryptionAdapterTest {

    private static final String KEY = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";
    private static final String NUMBER = "123456789012";

    @Test
    void roundTripsAccountNumber() {
        EncryptionPort.Ciphertext secret = adapter(KEY).encrypt(NUMBER);

        assertThat(secret.iv()).hasSize(AesGcmEncryptionAdapter.IV_LENGTH);
        assertThat(adapter(KEY).decrypt(secret.value(), secret.iv())).isEqualTo(NUMBER);
        assertThat(secret.value()).isNotEqualTo(NUMBER.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    @Test
    void usesAFreshIvAndCiphertext() {
        EncryptionPort.Ciphertext first = adapter(KEY).encrypt(NUMBER);
        EncryptionPort.Ciphertext second = adapter(KEY).encrypt(NUMBER);

        assertThat(first.iv()).isNotEqualTo(second.iv());
        assertThat(first.value()).isNotEqualTo(second.value());
    }

    @Test
    void rejectsTamperedCiphertextAndAnotherKey() {
        EncryptionPort.Ciphertext secret = adapter(KEY).encrypt(NUMBER);
        byte[] tampered = secret.value().clone();
        tampered[0] ^= 0x01;
        String otherKey = Base64.getEncoder().encodeToString(new byte[AesGcmEncryptionAdapter.KEY_LENGTH]);

        assertUnavailable(() -> adapter(KEY).decrypt(tampered, secret.iv()));
        assertUnavailable(() -> adapter(otherKey).decrypt(secret.value(), secret.iv()));
    }

    @Test
    void missingOrInvalidKeyFailsWhenUsed() {
        assertThat(adapter(" ")).isNotNull();
        assertUnavailable(() -> adapter(" ").encrypt(NUMBER));
        assertUnavailable(() -> adapter(Base64.getEncoder().encodeToString(new byte[16])).encrypt(NUMBER));
        assertUnavailable(() -> adapter("not-base64!!!").encrypt(NUMBER));
    }

    private static void assertUnavailable(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOf(BusinessException.class)
                .extracting(error -> ((BusinessException) error).getErrorCode())
                .isEqualTo(CreatorErrorCode.PAYOUT_ACCOUNT_UNAVAILABLE);
    }

    private static AesGcmEncryptionAdapter adapter(String key) {
        return new AesGcmEncryptionAdapter(new PayoutAccountEncryptionProperties(key));
    }
}
