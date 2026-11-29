package com.pickong.admin.application.port.out;

import com.pickong.admin.application.port.in.AdminSessionUseCase.Account;
import java.util.Optional;

public interface AdminAccountPort {
    Optional<Credentials> findCredentials(String username);

    Optional<Account> findActiveAccount(long id);

    record Credentials(Account account, boolean active, String passwordHash) {
        @Override
        public String toString() {
            return "Admin credentials for " + account.id();
        }
    }
}
