package com.pickong.creator.application.port.in;

import com.pickong.creator.application.dto.SellerEligibility;

public interface SellerQueryUseCase {
    /** Locks the member and existing qualification in the caller's transaction, in that order. */
    SellerEligibility lockEligibility(long userId);
}
