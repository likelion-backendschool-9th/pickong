package com.pickong.creator.adapter.out.persistence;

import com.pickong.creator.adapter.out.persistence.entity.PayoutAccountJpaEntity;
import com.pickong.creator.adapter.out.persistence.repository.PayoutAccountJpaRepository;
import com.pickong.creator.application.port.out.PayoutAccountPersistencePort;
import com.pickong.creator.domain.model.PayoutAccount;
import java.util.Optional;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
public class PayoutAccountPersistenceAdapter implements PayoutAccountPersistencePort {

    private final PayoutAccountJpaRepository accounts;

    public PayoutAccountPersistenceAdapter(PayoutAccountJpaRepository accounts) {
        this.accounts = accounts;
    }

    @Override
    public boolean existsByUserId(long userId) {
        return accounts.existsByUserId(userId);
    }

    @Override
    public Optional<PayoutAccount> findByUserId(long userId) {
        return accounts.findByUserId(userId).map(PayoutAccountJpaEntity::toDomain);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public PayoutAccount save(PayoutAccount incoming) {
        return findByUserId(incoming.getUserId())
                .map(current -> update(current.replace(incoming.getBankName(), incoming.getAccountNumberCiphertext(),
                        incoming.getAccountNumberIv(), incoming.getAccountHolder(), incoming.getUpdatedAt())))
                .orElseGet(() -> insert(incoming));
    }

    private PayoutAccount insert(PayoutAccount account) {
        if (account.getId() != null) {
            throw new IllegalArgumentException("신규 정산 계좌만 추가할 수 있습니다.");
        }
        return accounts.saveAndFlush(PayoutAccountJpaEntity.from(account)).toDomain();
    }

    private PayoutAccount update(PayoutAccount account) {
        if (account.getId() == null) {
            throw new IllegalArgumentException("저장된 정산 계좌만 수정할 수 있습니다.");
        }
        PayoutAccountJpaEntity entity = accounts.findById(account.getId())
                .orElseThrow(() -> new IllegalArgumentException("저장된 정산 계좌만 수정할 수 있습니다."));
        entity.replace(account);
        return accounts.saveAndFlush(entity).toDomain();
    }
}
