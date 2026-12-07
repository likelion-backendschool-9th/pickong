package com.pickong.creator.domain.model;

import java.time.OffsetDateTime;
import java.util.Arrays;

/** 회원당 하나의 정산 계좌. 계좌번호는 암호문과 IV만 가집니다. */
public final class PayoutAccount {

    private final Long id;
    private final long userId;
    private final String bankName;
    private final byte[] accountNumberCiphertext;
    private final byte[] accountNumberIv;
    private final String accountHolder;
    private final OffsetDateTime createdAt;
    private final OffsetDateTime updatedAt;

    private PayoutAccount(Long id, long userId, String bankName, byte[] accountNumberCiphertext, byte[] accountNumberIv,
            String accountHolder, OffsetDateTime createdAt, OffsetDateTime updatedAt) {
        this.id = id;
        this.userId = userId;
        this.bankName = bankName;
        this.accountNumberCiphertext = accountNumberCiphertext.clone();
        this.accountNumberIv = accountNumberIv.clone();
        this.accountHolder = accountHolder;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public static PayoutAccount create(long userId, String bankName, byte[] ciphertext, byte[] iv, String holder,
            OffsetDateTime now) {
        return new PayoutAccount(null, userId, bankName, ciphertext, iv, holder, now, now);
    }

    public static PayoutAccount restore(long id, long userId, String bankName, byte[] ciphertext, byte[] iv, String holder,
            OffsetDateTime createdAt, OffsetDateTime updatedAt) {
        return new PayoutAccount(id, userId, bankName, ciphertext, iv, holder, createdAt, updatedAt);
    }

    public PayoutAccount replace(String bankName, byte[] ciphertext, byte[] iv, String holder, OffsetDateTime now) {
        return new PayoutAccount(id, userId, bankName, ciphertext, iv, holder, createdAt, now);
    }

    public Long getId() {
        return id;
    }

    public long getUserId() {
        return userId;
    }

    public String getBankName() {
        return bankName;
    }

    public byte[] getAccountNumberCiphertext() {
        return accountNumberCiphertext.clone();
    }

    public byte[] getAccountNumberIv() {
        return accountNumberIv.clone();
    }

    public String getAccountHolder() {
        return accountHolder;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }

    public boolean sameSecret(byte[] ciphertext, byte[] iv) {
        return Arrays.equals(accountNumberCiphertext, ciphertext) && Arrays.equals(accountNumberIv, iv);
    }
}
