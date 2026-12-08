package com.pickong.creator.domain;

/** 계좌번호는 마지막 4자리만 보여 줍니다. 4자리 이하는 숫자를 보여 주지 않습니다. */
public final class PayoutAccountNumbers {

    private PayoutAccountNumbers() {
    }

    public static String mask(String digits) {
        if (digits == null || digits.isEmpty()) {
            return "";
        }
        if (digits.length() <= 4) {
            return "*".repeat(digits.length());
        }
        return "*".repeat(digits.length() - 4) + digits.substring(digits.length() - 4);
    }
}
