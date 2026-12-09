package com.pickong.user.application.service;

import com.pickong.user.application.dto.InterestCatalogGroup;
import com.pickong.user.application.port.in.UserInterestUseCase;
import com.pickong.user.application.port.out.UserInterestPersistencePort;
import com.pickong.user.domain.vo.Interest;
import com.pickong.user.domain.vo.InterestGroup;
import com.pickong.user.domain.vo.InterestSelection;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserInterestService implements UserInterestUseCase {

    // 목록은 enum이라 바뀌지 않으니 한 번만 만듦
    private static final List<InterestCatalogGroup> CATALOG = Arrays.stream(InterestGroup.values())
            .map(group -> new InterestCatalogGroup(group.name(), group.min(), group.max(),
                    Arrays.stream(Interest.values())
                            .filter(interest -> interest.group() == group)
                            .map(interest -> new InterestCatalogGroup.Item(interest.name(), interest.label(), interest.category()))
                            .toList()))
            .toList();

    private final UserInterestPersistencePort interestPersistencePort;
    private final Clock clock;

    public UserInterestService(UserInterestPersistencePort interestPersistencePort, Clock clock) {
        this.interestPersistencePort = interestPersistencePort;
        this.clock = clock;
    }

    @Override
    public List<InterestCatalogGroup> catalog() {
        return CATALOG;
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> getInterests(Long userId) {
        return inCatalogOrder(interestPersistencePort.findCodes(userId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> getPlaceCategories(Long userId) {
        return interestPersistencePort.findCodes(userId).stream()
                .map(code -> Interest.fromCode(code).map(Interest::category).orElse(null))
                .filter(Objects::nonNull)
                .distinct()
                .sorted()
                .toList();
    }

    @Override
    @Transactional
    public List<String> replaceInterests(Long userId, Collection<String> codes) {
        // 1. 규칙 검증(실패하면 저장 전에 400) → 2. 통째로 바꿈
        InterestSelection selection = InterestSelection.of(codes);
        Set<String> toSave = selection.interests().stream().map(Interest::name).collect(Collectors.toUnmodifiableSet());
        interestPersistencePort.replace(userId, toSave, OffsetDateTime.now(clock));
        return inCatalogOrder(toSave);
    }

    /** 응답 순서를 목록(enum 선언) 순서로 맞춤. 목록에서 빠진 옛 코드가 DB에 남아 있으면 응답에서 뺌 */
    private static List<String> inCatalogOrder(Set<String> codes) {
        return Arrays.stream(Interest.values()).map(Interest::name).filter(codes::contains).toList();
    }
}
