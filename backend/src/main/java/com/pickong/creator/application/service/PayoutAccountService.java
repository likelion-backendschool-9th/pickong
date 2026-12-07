package com.pickong.creator.application.service;

import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.creator.application.port.in.PayoutAccountUseCase;
import com.pickong.creator.application.port.out.EncryptionPort;
import com.pickong.creator.application.port.out.PayoutAccountPersistencePort;
import com.pickong.creator.domain.CreatorErrorCode;
import com.pickong.creator.domain.PayoutAccountNumbers;
import com.pickong.creator.domain.model.PayoutAccount;
import com.pickong.user.application.port.in.UserStatusUseCase;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PayoutAccountService implements PayoutAccountUseCase {

    static final Set<String> BANKS = Set.of(
            "국민은행", "신한은행", "우리은행", "하나은행", "농협은행", "기업은행", "카카오뱅크", "토스뱅크", "케이뱅크");

    private final PayoutAccountPersistencePort accounts;
    private final EncryptionPort encryption;
    private final UserStatusUseCase users;
    private final Clock clock;

    public PayoutAccountService(PayoutAccountPersistencePort accounts, EncryptionPort encryption,
            UserStatusUseCase users, Clock clock) {
        this.accounts = accounts;
        this.encryption = encryption;
        this.users = users;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public PayoutAccountView get(long userId) {
        return find(userId).orElseThrow(() -> new BusinessException(CreatorErrorCode.PAYOUT_ACCOUNT_NOT_FOUND));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PayoutAccountView> find(long userId) {
        return accounts.findByUserId(userId).map(account ->
                view(account, encryption.decrypt(account.getAccountNumberCiphertext(), account.getAccountNumberIv())));
    }

    @Override
    @Transactional
    public PayoutAccountView save(long userId, SaveCommand command) {
        if (userId <= 0 || command == null) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        String bank = requireBank(command.bank());
        String number = requireAccountNumber(command.accountNumber());
        String holder = requireHolder(command.holder());
        EncryptionPort.Ciphertext secret = encryption.encrypt(number);
        users.lock(userId);
        OffsetDateTime now = OffsetDateTime.now(clock).truncatedTo(ChronoUnit.MICROS);
        PayoutAccount saved = accounts.save(PayoutAccount.create(userId, bank, secret.value(), secret.iv(), holder, now));
        return view(saved, number);
    }

    private static PayoutAccountView view(PayoutAccount account, String number) {
        return new PayoutAccountView(account.getBankName(), PayoutAccountNumbers.mask(number), account.getAccountHolder(),
                account.getUpdatedAt());
    }

    private static String requireBank(String bank) {
        if (bank == null || !BANKS.contains(bank.strip())) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        return bank.strip();
    }

    private static String requireAccountNumber(String number) {
        if (number == null || !number.matches("\\d{10,14}")) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        return number;
    }

    private static String requireHolder(String holder) {
        if (holder == null || holder.isBlank() || holder.strip().length() > 30) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        return holder.strip();
    }
}
