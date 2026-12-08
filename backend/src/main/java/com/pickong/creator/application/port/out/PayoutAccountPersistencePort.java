package com.pickong.creator.application.port.out;

import com.pickong.creator.domain.model.PayoutAccount;
import java.util.Optional;

public interface PayoutAccountPersistencePort {

    boolean existsByUserId(long userId);

    Optional<PayoutAccount> findByUserId(long userId);

    /** 회원 행을 잠근 뒤 없으면 추가하고 있으면 바꿉니다. 회원당 한 행만 남깁니다. */
    PayoutAccount save(PayoutAccount account);
}
