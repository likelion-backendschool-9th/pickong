package com.pickong.place.application.service;

import com.pickong.common.error.BusinessException;
import com.pickong.place.application.dto.PinColorsResult;
import com.pickong.place.application.dto.UpdatePinColorsCommand;
import com.pickong.place.application.port.in.PinColorUseCase;
import com.pickong.place.application.port.out.PinColorPersistencePort;
import com.pickong.place.domain.PlaceErrorCode;
import com.pickong.place.domain.model.PinColors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class PinColorService implements PinColorUseCase {

    private final PinColorPersistencePort pinColors;

    public PinColorService(PinColorPersistencePort pinColors) {
        this.pinColors = pinColors;
    }

    @Override
    public PinColorsResult get(long userId) {
        return PinColorsResult.from(pinColors.findByUserId(userId));
    }

    @Override
    @Transactional
    public PinColorsResult update(UpdatePinColorsCommand command) {
        if (command.saved() == null && command.system() == null) {
            throw new BusinessException(PlaceErrorCode.INVALID_PIN_COLORS);
        }
        PinColors next = pinColors.findByUserId(command.userId());
        // 둘 다 먼저 검증한 뒤 저장합니다. 한쪽이 잘못되면 아무것도 바꾸지 않습니다.
        if (command.saved() != null) {
            next = next.withSaved(command.saved());
        }
        if (command.system() != null) {
            next = next.withSystem(command.system());
        }
        // 보낸 쪽만 저장해, 저장 핀만 바꿔도 카테고리 기본 색이 회원 행으로 굳지 않게 합니다.
        if (command.saved() != null) {
            pinColors.saveSaved(command.userId(), next.saved());
        }
        if (command.system() != null) {
            pinColors.saveSystem(command.userId(), next.system());
        }
        return PinColorsResult.from(next);
    }

    @Override
    @Transactional
    public void deleteAllOf(long userId) {
        pinColors.deleteByUserId(userId);
    }
}
