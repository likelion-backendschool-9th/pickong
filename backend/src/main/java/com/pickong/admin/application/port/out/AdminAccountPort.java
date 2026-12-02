package com.pickong.admin.application.port.out;

import com.pickong.admin.application.dto.AdminAccount;
import java.util.Optional;

public interface AdminAccountPort {
    Optional<Credentials> findCredentials(String username);

    Optional<AdminAccount> findActiveAccount(long id);

    Optional<AdminAccount> lockActiveAccountForShare(long id);

    record Credentials(AdminAccount account, boolean active, String passwordHash) {
        @Override
        public String toString() {
            return "Admin credentials for " + account.id();
        }
    }
}
