package com.pickong.admin.application.port.out;

import com.pickong.admin.domain.model.Admin;
import java.util.Optional;

/** 관리자 계정 애그리거트 저장소 (#502 계정 관리) */
public interface AdminPersistencePort {

    /** 행을 쓰기 잠금하고 읽습니다. 호출자 트랜잭션 안에서만 씁니다 */
    Optional<Admin> findByIdForUpdate(long id);

    boolean existsByUsername(String username);

    /** 새 계정이면 INSERT 후 id가 채워진 값을 돌려줍니다. 아이디가 겹치면 ADMIN_USERNAME_TAKEN */
    Admin save(Admin admin);
}
