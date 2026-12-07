package com.pickong.savedplace.adapter.in.event;

import com.pickong.savedplace.application.port.in.SavedPlaceCommandUseCase;
import com.pickong.user.domain.event.UserWithdrawnEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * 탈퇴 회원 익명화(UserWithdrawnEvent)를 받아 그 회원의 저장 장소를 지웁니다 (#357).
 * 저장 장소 · 메모 · 사진은 본인만 보는 개인 데이터라 남길 이유가 없습니다(backend_blueprint '회원 탈퇴 결정').
 * <p>
 * <b>동기 · 같은 트랜잭션</b>(@EventListener)입니다. 여기서 실패하면 익명화까지 되돌아가 회원이 탈퇴 중으로 남고,
 * 다음 날 예약 작업이 다시 처리합니다. 이미 지웠으면 아무것도 하지 않아 여러 번 불려도 결과가 같습니다.
 */
@Component
public class SavedPlaceWithdrawalListener {

    private final SavedPlaceCommandUseCase savedPlaces;

    public SavedPlaceWithdrawalListener(SavedPlaceCommandUseCase savedPlaces) {
        this.savedPlaces = savedPlaces;
    }

    @EventListener
    public void on(UserWithdrawnEvent event) {
        savedPlaces.deleteAllOf(event.userId());
    }
}
