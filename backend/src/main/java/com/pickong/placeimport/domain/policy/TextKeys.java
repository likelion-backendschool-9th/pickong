package com.pickong.placeimport.domain.policy;

import java.util.Locale;

/** 이름 · 주소를 비교하기 위한 키: 공백과 문장 부호를 빼고 소문자로 바꿉니다. "카페 온유"와 "카페온유"가 같아집니다. */
final class TextKeys {

    private TextKeys() {
    }

    static String key(String text) {
        if (text == null) {
            return "";
        }
        StringBuilder key = new StringBuilder(text.length());
        text.codePoints()
                .filter(Character::isLetterOrDigit)
                .forEach(key::appendCodePoint);
        return key.toString().toLowerCase(Locale.ROOT);
    }

    static int length(String key) {
        return key.codePointCount(0, key.length());
    }
}
