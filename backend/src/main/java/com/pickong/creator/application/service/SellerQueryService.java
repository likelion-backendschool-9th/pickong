package com.pickong.creator.application.service;

import com.pickong.creator.application.dto.SellerEligibility;
import com.pickong.creator.application.port.in.SellerQueryUseCase;
import com.pickong.creator.application.port.out.CreatorQualificationPersistencePort;
import com.pickong.user.application.port.in.UserStatusUseCase;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SellerQueryService implements SellerQueryUseCase {
    private final UserStatusUseCase users;
    private final CreatorQualificationPersistencePort qualifications;

    public SellerQueryService(UserStatusUseCase users, CreatorQualificationPersistencePort qualifications) {
        this.users = users;
        this.qualifications = qualifications;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public SellerEligibility lockEligibility(long userId) {
        boolean active = users.isActiveForUpdate(userId);
        return qualifications.findByUserIdForUpdate(userId)
                .map(creator -> new SellerEligibility(active, creator.getStatus(), creator.getId()))
                .orElseGet(() -> new SellerEligibility(active, null, null));
    }
}
