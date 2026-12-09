package com.pickong.notification.application.port.in;

import com.pickong.notification.application.dto.NewNotification;
import com.pickong.notification.application.dto.NotificationPage;

/**
 * 앱 안 알림: 목록 · 안 읽은 수 · 읽음 · 생성(리스너용) · 탈퇴 정리.
 * <p>
 * 목록과 안 읽은 수는 같은 기준으로 "보이는 알림"만 셉니다: 한 사람이 정상(ACTIVE)이고 차단 사이가 아니며,
 * 대상 게시물 · 댓글이 지워지거나 숨겨지지 않았고 받는 사람이 그 게시물을 아직 볼 수 있는 것.
 */
public interface NotificationUseCase {

    /** 내 알림 최근 순. cursor는 이전 페이지의 nextCursor(이 id보다 오래된 것), 처음이면 null */
    NotificationPage list(long userId, Long cursor, int size);

    /** 안 읽은 알림 수 (종 아이콘 점) */
    long unreadCount(long userId);

    /** 알림 하나 읽음. 이미 읽었으면 그대로. 내 알림이 아니면 404 NOTIFICATION_NOT_FOUND */
    void markRead(long userId, long notificationId);

    /** 내 알림 모두 읽음 */
    void markAllRead(long userId);

    /**
     * 알림을 만들고 받는 사람에게 실시간으로 알립니다. 나에게 한 일이면 만들지 않고, 팔로우 · 좋아요는 같은 사람이 다시 해도
     * 하나만 남깁니다(일정 알림은 일정 하나에 하나). 다른 모듈의 커밋 후 이벤트 리스너와 일정 알림 스케줄러에서 부릅니다.
     *
     * @return 새로 저장했으면 true. 나에게 한 일이거나 이미 있어 넣지 않았으면 false
     */
    boolean notify(NewNotification notification);

    /**
     * 일정 날짜를 바꿨을 때(#495) 이 일정의 일정 알림을 지웁니다. 일정 알림은 일정 하나에 하나만 남으므로(ux_notifications_once),
     * 지워야 새 날짜에 다시 알릴 수 있습니다. 알림 목록은 일정의 지금 날짜를 보여 주므로 옛 날짜의 알림을 남기지 않습니다.
     * 없으면 아무것도 하지 않습니다.
     */
    void forgetPlanReminder(long userId, long planId);

    /** 탈퇴 익명화: 이 회원이 받은 알림과 이 회원이 한 일의 알림을 지웁니다. 여러 번 불려도 결과가 같습니다 */
    void deleteAllOf(long userId);
}
