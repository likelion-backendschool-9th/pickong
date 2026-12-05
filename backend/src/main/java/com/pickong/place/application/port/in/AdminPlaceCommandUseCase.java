package com.pickong.place.application.port.in;

import com.pickong.place.application.dto.AdminPlaceDetail;
import com.pickong.place.application.dto.CreateAdminPlaceCommand;
import com.pickong.place.application.dto.UpdateAdminPlaceCommand;
import java.util.UUID;

public interface AdminPlaceCommandUseCase {
    /** adminId는 인증된 관리자 주체에서 가져옵니다. */
    AdminPlaceDetail create(long adminId, CreateAdminPlaceCommand command);

    AdminPlaceDetail update(long adminId, UUID placeId, UpdateAdminPlaceCommand command);

    void delete(long adminId, UUID placeId);
}
