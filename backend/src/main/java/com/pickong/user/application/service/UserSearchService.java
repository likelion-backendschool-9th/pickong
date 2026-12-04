package com.pickong.user.application.service;

import com.pickong.user.application.dto.UserProfile;
import com.pickong.user.application.port.in.UserSearchUseCase;
import com.pickong.user.application.port.out.UserSearchPort;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 사용자 검색 (#367). 검색어를 맞춘 뒤 검색 포트에 넘깁니다.
 * 아이디는 영문 소문자로 저장하므로 자모 분해 없이 소문자로만 맞춥니다.
 */
@Service
@Transactional(readOnly = true)
public class UserSearchService implements UserSearchUseCase {

    private final UserSearchPort users;

    public UserSearchService(UserSearchPort users) {
        this.users = users;
    }

    @Override
    public List<UserProfile> search(long viewerId, String query) {
        String q = normalize(query);
        if (q.isEmpty()) {
            return List.of();
        }
        return users.search(viewerId, q, MAX_RESULTS);
    }

    /** 앞뒤 공백을 지우고, 맨 앞의 {@code @} 하나를 뗀 뒤(프론트도 떼고 보냄) 소문자로 맞춥니다. */
    static String normalize(String query) {
        String q = query == null ? "" : query.strip();
        if (q.startsWith("@")) {
            q = q.substring(1).strip();
        }
        return q.toLowerCase(Locale.ROOT);
    }
}
