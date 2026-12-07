package com.pickong.admin.application.port.in;

public interface AdminFinancialAccessUseCase {
    boolean isActive(long adminId);

    boolean lockFinancialWriteAccess(long adminId);
}
