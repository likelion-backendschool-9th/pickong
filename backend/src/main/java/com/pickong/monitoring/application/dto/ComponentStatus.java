package com.pickong.monitoring.application.dto;

/** latencyMs는 확인하지 않은(NOT_CONFIGURED) 항목이면 null */
public record ComponentStatus(String name, State state, Long latencyMs) {

    public enum State {
        UP, DOWN, NOT_CONFIGURED
    }
}
