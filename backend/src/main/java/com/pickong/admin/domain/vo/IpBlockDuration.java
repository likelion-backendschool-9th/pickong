package com.pickong.admin.domain.vo;

import java.time.Duration;
import java.util.Arrays;
import java.util.Optional;

/** IP 차단 기간 (#502). 요청 값은 code(1H · 1D · 7D · 30D · PERMANENT) */
public enum IpBlockDuration {
    ONE_HOUR("1H", Duration.ofHours(1)),
    ONE_DAY("1D", Duration.ofDays(1)),
    SEVEN_DAYS("7D", Duration.ofDays(7)),
    THIRTY_DAYS("30D", Duration.ofDays(30)),
    PERMANENT("PERMANENT", null);

    private final String code;
    private final Duration length;

    IpBlockDuration(String code, Duration length) {
        this.code = code;
        this.length = length;
    }

    public static Optional<IpBlockDuration> fromCode(String code) {
        return Arrays.stream(values()).filter(value -> value.code.equals(code)).findFirst();
    }

    public String code() {
        return code;
    }

    /** 무기한이면 empty */
    public Optional<Duration> length() {
        return Optional.ofNullable(length);
    }
}
