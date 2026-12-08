package com.pickong.creator.adapter.out.external.crypto;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 정산 계좌 암호화 키. 비어 있어도 앱은 시작하며, 계좌 기능만 실패합니다.
 *
 * @param encryptionKey Base64로 인코딩한 32바이트 키. 환경변수 PAYOUT_ACCOUNT_ENCRYPTION_KEY
 */
@ConfigurationProperties("pickong.creator.payout-account")
public record PayoutAccountEncryptionProperties(String encryptionKey) {
}
