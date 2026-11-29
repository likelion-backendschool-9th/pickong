package com.pickong.admin.application.port.in;

import com.pickong.admin.domain.vo.AdminRole;

public interface AdminSessionUseCase {
    Account authenticate(String username, String password, String clientAddress);

    Account activeAccount(long adminId);

    record Account(long id, AdminRole role) { }
}
