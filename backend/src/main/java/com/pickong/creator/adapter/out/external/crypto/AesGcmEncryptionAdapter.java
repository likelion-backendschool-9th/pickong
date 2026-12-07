package com.pickong.creator.adapter.out.external.crypto;

import com.pickong.common.error.BusinessException;
import com.pickong.creator.application.port.out.EncryptionPort;
import com.pickong.creator.domain.CreatorErrorCode;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

/** AES-256-GCM. 키와 계좌번호 원문·암호문은 로그에 남기지 않습니다. */
@Component
@EnableConfigurationProperties(PayoutAccountEncryptionProperties.class)
public class AesGcmEncryptionAdapter implements EncryptionPort {

    static final int KEY_LENGTH = 32;
    static final int IV_LENGTH = 12;
    private static final int TAG_BITS = 128;
    private static final Logger log = LoggerFactory.getLogger(AesGcmEncryptionAdapter.class);

    private final PayoutAccountEncryptionProperties properties;
    private final SecureRandom random = new SecureRandom();

    public AesGcmEncryptionAdapter(PayoutAccountEncryptionProperties properties) {
        this.properties = properties;
    }

    @Override
    public Ciphertext encrypt(String plaintext) {
        byte[] iv = new byte[IV_LENGTH];
        random.nextBytes(iv);
        try {
            Cipher cipher = cipher();
            cipher.init(Cipher.ENCRYPT_MODE, key(), new GCMParameterSpec(TAG_BITS, iv));
            return new Ciphertext(cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8)), iv.clone());
        } catch (GeneralSecurityException exception) {
            log.error("정산 계좌 암호화를 처리하지 못했습니다 ({})", exception.getClass().getSimpleName());
            throw new BusinessException(CreatorErrorCode.PAYOUT_ACCOUNT_UNAVAILABLE);
        }
    }

    @Override
    public String decrypt(byte[] ciphertext, byte[] iv) {
        try {
            Cipher cipher = cipher();
            cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(TAG_BITS, iv));
            return new String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException exception) {
            log.error("정산 계좌 복호화를 처리하지 못했습니다 ({})", exception.getClass().getSimpleName());
            throw new BusinessException(CreatorErrorCode.PAYOUT_ACCOUNT_UNAVAILABLE);
        }
    }

    private Cipher cipher() throws GeneralSecurityException {
        return Cipher.getInstance("AES/GCM/NoPadding");
    }

    private SecretKeySpec key() {
        String configured = properties.encryptionKey();
        if (configured == null || configured.isBlank()) {
            log.error("정산 계좌 암호화 키가 없습니다.");
            throw new BusinessException(CreatorErrorCode.PAYOUT_ACCOUNT_UNAVAILABLE);
        }
        byte[] decoded;
        try {
            decoded = Base64.getDecoder().decode(configured.trim());
        } catch (IllegalArgumentException exception) {
            log.error("정산 계좌 암호화 키 형식이 올바르지 않습니다.");
            throw new BusinessException(CreatorErrorCode.PAYOUT_ACCOUNT_UNAVAILABLE);
        }
        if (decoded.length != KEY_LENGTH) {
            log.error("정산 계좌 암호화 키 길이가 올바르지 않습니다.");
            throw new BusinessException(CreatorErrorCode.PAYOUT_ACCOUNT_UNAVAILABLE);
        }
        return new SecretKeySpec(decoded, "AES");
    }
}
