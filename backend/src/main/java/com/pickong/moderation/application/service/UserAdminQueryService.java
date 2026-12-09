package com.pickong.moderation.application.service;

import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.feed.application.dto.AdminMemberContent;
import com.pickong.feed.application.port.in.AdminMemberContentQueryUseCase;
import com.pickong.moderation.application.dto.AdminUserView;
import com.pickong.moderation.application.dto.AdminUserView.ActiveSanction;
import com.pickong.moderation.application.dto.MemberOverview;
import com.pickong.moderation.application.dto.ReceivedReports;
import com.pickong.moderation.application.port.in.UserAdminQueryUseCase;
import com.pickong.moderation.application.port.out.AdminUserQueryPort;
import com.pickong.moderation.application.port.out.MemberReportQueryPort;
import com.pickong.moderation.application.port.out.SanctionPersistencePort;
import com.pickong.moderation.domain.model.Sanction;
import com.pickong.moderation.domain.vo.SanctionType;
import com.pickong.user.application.dto.AdminMemberProfile;
import com.pickong.user.application.port.in.UserQueryUseCase;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class UserAdminQueryService implements UserAdminQueryUseCase {
    private static final int RECENT_LIMIT = 20;
    private final AdminUserQueryPort users;
    private final UserQueryUseCase members;
    private final AdminMemberContentQueryUseCase content;
    private final MemberReportQueryPort reports;
    private final SanctionPersistencePort sanctions;
    private final Clock clock;

    public UserAdminQueryService(AdminUserQueryPort users, UserQueryUseCase members, AdminMemberContentQueryUseCase content,
            MemberReportQueryPort reports, SanctionPersistencePort sanctions, Clock clock) {
        this.users = users;
        this.members = members;
        this.content = content;
        this.reports = reports;
        this.sanctions = sanctions;
        this.clock = clock;
    }

    @Override
    public long countSanctionedUsers() {
        return users.countSanctionedUsers(OffsetDateTime.now(clock));
    }

    @Override
    public List<AdminUserView> list(String query, String filter) {
        String selected = filter == null || filter.isBlank() ? "ALL" : filter.strip();
        if (!List.of("ALL", "REPORTED", "SANCTIONED").contains(selected)) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        String search = query == null ? "" : query.strip();
        return users.findUsers(search, OffsetDateTime.now(clock)).stream()
                .filter(user -> switch (selected) {
                    case "REPORTED" -> user.reportCount() > 0;
                    case "SANCTIONED" -> !user.sanctions().isEmpty();
                    default -> true;
                })
                .sorted(Comparator.comparingLong(AdminUserView::reportCount).reversed()
                        .thenComparing(Comparator.comparingLong(AdminUserView::id).reversed()))
                .toList();
    }

    @Override
    public MemberOverview overview(long userId) {
        AdminMemberProfile member = members.findForAdmin(userId);
        OffsetDateTime now = OffsetDateTime.now(clock);
        AdminMemberContent written = content.recentByAuthor(userId);
        ReceivedReports received = reports.findAgainstUser(userId, RECENT_LIMIT);
        List<Sanction> history = sanctions.findRecentByUserId(userId, RECENT_LIMIT);
        List<ActiveSanction> active = sanctions.findOpenByUserId(userId).stream()
                .filter(sanction -> sanction.isEffectiveAt(now))
                .sorted(Comparator.comparingInt((Sanction sanction) -> sanction.getType() == SanctionType.WARNING ? 1 : 0)
                        .thenComparing(Sanction::getCreatedAt, Comparator.reverseOrder())
                        .thenComparing(Sanction::getId, Comparator.reverseOrder()))
                .map(sanction -> new ActiveSanction(sanction.getId(), sanction.getType(), sanction.getReason(),
                        sanction.getCreatedAt(), sanction.getSuspendedUntil()))
                .toList();
        AdminUserView user = new AdminUserView(member.id(), member.username(), member.nickname(), member.profileImageUrl(),
                received.total(), written.postCount(), member.status(), active);
        return new MemberOverview(user, member.joinedAt(), member.followerCount(), member.followingCount(),
                written.commentCount(), written.posts(), written.comments(), received.latest(), history);
    }
}
