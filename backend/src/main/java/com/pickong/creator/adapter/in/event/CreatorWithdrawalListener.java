package com.pickong.creator.adapter.in.event;

import com.pickong.creator.application.port.in.CreatorUseCase;
import com.pickong.user.domain.event.UserWithdrawnEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class CreatorWithdrawalListener {

    private final CreatorUseCase creators;

    @EventListener
    public void on(UserWithdrawnEvent event) {
        creators.redactWithdrawnMember(event.userId());
    }
}
