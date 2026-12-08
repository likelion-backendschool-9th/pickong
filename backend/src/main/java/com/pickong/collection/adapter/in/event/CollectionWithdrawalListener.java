package com.pickong.collection.adapter.in.event;

import com.pickong.collection.application.port.in.CollectionCommandUseCase;
import com.pickong.user.domain.event.UserWithdrawnEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * 탈퇴 회원 익명화(UserWithdrawnEvent)를 받아 그 회원의 컬렉션을 소프트 삭제하고 판매를 멈춥니다 (#357).
 * 판매한 컬렉션도 같습니다. 행은 남아 구매 · 버전 기록이 그대로이고, 구매자는 산 버전을 계속 봅니다
 * (backend_blueprint '회원 탈퇴 결정').
 * <p>
 * <b>동기 · 같은 트랜잭션</b>(@EventListener)입니다. 여기서 실패하면 익명화까지 되돌아가 회원이 탈퇴 중으로 남고,
 * 다음 날 예약 작업이 다시 처리합니다. 이미 지운 컬렉션은 건너뛰어 여러 번 불려도 결과가 같습니다.
 * 구성 장소(collection_places)는 savedplace가 저장 장소를 지울 때 SavedPlaceDeletingListener가 정리합니다.
 */
@Component
public class CollectionWithdrawalListener {

    private final CollectionCommandUseCase collections;

    public CollectionWithdrawalListener(CollectionCommandUseCase collections) {
        this.collections = collections;
    }

    @EventListener
    public void on(UserWithdrawnEvent event) {
        collections.deleteAllOf(event.userId());
    }
}
