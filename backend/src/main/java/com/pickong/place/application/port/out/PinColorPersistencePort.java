package com.pickong.place.application.port.out;

import com.pickong.place.domain.model.PinColors;
import com.pickong.place.domain.vo.SavedPinColor;
import com.pickong.place.domain.vo.SavedPinTarget;
import com.pickong.place.domain.vo.SystemPinColor;
import java.util.Map;

/**
 * 회원별 핀 색 설정 저장소. 구현은 place 모듈 어댑터만 가집니다.
 * <p>카테고리 목록 · 기본 색은 place_categories, 회원이 고른 색은 user_category_pin_colors · user_saved_pin_colors에 있습니다.
 */
public interface PinColorPersistencePort {

    /** 모든 카테고리를 채운 설정. 저장한 값이 없는 항목은 기본 색입니다. */
    PinColors findByUserId(long userId);

    /** 저장 핀 색(모든 방문 상태)을 덮어씁니다. */
    void saveSaved(long userId, Map<SavedPinTarget, SavedPinColor> colors);

    /** 시스템 핀 색(카테고리 코드 → 색, 모든 카테고리)을 덮어씁니다. */
    void saveSystem(long userId, Map<String, SystemPinColor> colors);

    /** 이 회원의 저장 핀 · 시스템 핀 색 행을 모두 지웁니다. 없으면 아무것도 하지 않습니다. */
    void deleteByUserId(long userId);
}
