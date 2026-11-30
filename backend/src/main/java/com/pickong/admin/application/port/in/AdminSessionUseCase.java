package com.pickong.admin.application.port.in;

import com.pickong.admin.application.dto.AdminAccount;

public interface AdminSessionUseCase {
    AdminAccount authenticate(String username, String password, String clientAddress);

    AdminAccount activeAccount(long adminId);
}
