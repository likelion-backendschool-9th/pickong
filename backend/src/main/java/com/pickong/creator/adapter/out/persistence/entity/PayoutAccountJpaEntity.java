package com.pickong.creator.adapter.out.persistence.entity;

import com.pickong.creator.domain.model.PayoutAccount;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** payout_accounts. 계좌번호 원문은 저장하지 않습니다. */
@Entity
@Table(name = "payout_accounts")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PayoutAccountJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, unique = true)
    private Long userId;

    @Column(name = "bank_name", nullable = false, length = 30)
    private String bankName;

    @Column(name = "account_number_ciphertext", nullable = false, columnDefinition = "bytea")
    private byte[] accountNumberCiphertext;

    @Column(name = "account_number_iv", nullable = false, columnDefinition = "bytea")
    private byte[] accountNumberIv;

    @Column(name = "account_holder", nullable = false, length = 30)
    private String accountHolder;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    public static PayoutAccountJpaEntity from(PayoutAccount account) {
        PayoutAccountJpaEntity entity = new PayoutAccountJpaEntity();
        entity.userId = account.getUserId();
        entity.bankName = account.getBankName();
        entity.accountNumberCiphertext = account.getAccountNumberCiphertext();
        entity.accountNumberIv = account.getAccountNumberIv();
        entity.accountHolder = account.getAccountHolder();
        entity.createdAt = account.getCreatedAt();
        entity.updatedAt = account.getUpdatedAt();
        return entity;
    }

    public void replace(PayoutAccount account) {
        bankName = account.getBankName();
        accountNumberCiphertext = account.getAccountNumberCiphertext();
        accountNumberIv = account.getAccountNumberIv();
        accountHolder = account.getAccountHolder();
        updatedAt = account.getUpdatedAt();
    }

    public PayoutAccount toDomain() {
        return PayoutAccount.restore(id, userId, bankName, accountNumberCiphertext, accountNumberIv, accountHolder,
                createdAt, updatedAt);
    }
}
