package com.pickong.common.domain;

import java.util.Optional;

/**
 * 검색어의 한글 입력 상태 처리. 두벌식 입력기의 조합 방식 때문에 생기는 두 경우를 다룹니다.
 * 장소 이름 검색(#366)과 컬렉션 제목 검색(#410)이 같은 규칙으로 쓰므로 공유 커널에 둡니다(backend_blueprint 4.5).
 * <ul>
 *   <li>입력 도중: 다음 글자의 첫 자음이 앞 글자 받침으로 먼저 붙습니다({@code 블루} + {@code ㅂ} → {@code 블룹}).</li>
 *   <li>자음만 입력: 이어 친 두 자음이 겹자음 한 글자로 합쳐집니다({@code ㅂ} + {@code ㅅ} → {@code ㅄ}).</li>
 * </ul>
 */
public final class HangulQueryPolicy {

    private static final int SYLLABLE_FIRST = 0xAC00;
    private static final int SYLLABLE_LAST = 0xD7A3;
    private static final int JONGSEONG_COUNT = 28;
    /** 호환 자모의 자음 범위 (ㄱ~ㅎ, 겹자음 포함) */
    private static final char CONSONANT_FIRST = 'ㄱ';
    private static final char CONSONANT_LAST = 'ㅎ';

    /** 받침 번호(1~27) - 1 → 호환 자모. 호환 자모는 NFKD로 초성 자모가 되어 장소 이름 · 컬렉션 제목의 초성과 같은 문자가 됩니다 */
    private static final String JONGSEONG = "ㄱㄲㄳㄴㄵㄶㄷㄹㄺㄻㄼㄽㄾㄿㅀㅁㅂㅄㅅㅆㅇㅈㅊㅋㅌㅍㅎ";

    private HangulQueryPolicy() {
    }

    /**
     * 검색어(앞뒤 공백 제외)가 한글 자음 한 글자뿐인지({@code ㅂ}, {@code ㅆ}). 입력기가 음절을 만들기 전에 잠깐 멈추면 나가는 검색어로,
     * 초성에 그 자음이 들어간 거의 모든 행에 걸려 쓸모가 없고 인덱스도 쓰지 못합니다(#432).
     * 겹자음 한 글자({@code ㅄ})는 풀면 자음 두 개라 해당하지 않습니다. 쌍자음({@code ㄲ})은 풀리지 않는 한 자음이라 해당합니다.
     */
    public static boolean isSingleInitialConsonant(String query) {
        if (query == null) {
            return false;
        }
        String q = query.strip();
        if (q.length() != 1) {
            return false;
        }
        char c = q.charAt(0);
        return c >= CONSONANT_FIRST && c <= CONSONANT_LAST && splitCompound(c) == null;
    }

    /**
     * 겹자음 한 글자를 자음 두 개로 풉니다({@code ㅅㅌㅄ} → {@code ㅅㅌㅂㅅ}).
     * 이름 · 제목의 초성은 한 글자에 하나뿐이라, 겹자음은 풀어야 초성 검색에 걸립니다.
     */
    public static String splitCompoundConsonants(String query) {
        StringBuilder result = new StringBuilder(query.length());
        query.codePoints().forEach(c -> {
            String split = Character.isBmpCodePoint(c) ? splitCompound((char) c) : null;
            if (split == null) {
                result.appendCodePoint(c);
            } else {
                result.append(split);
            }
        });
        return result.toString();
    }

    /**
     * 마지막 글자의 받침을 다음 글자의 첫 자음으로 옮긴 검색어({@code 블룹} → {@code 블루ㅂ}).
     * 겹받침은 뒤 자음만 옮깁니다({@code 읽} → {@code 일ㄱ}). 마지막 글자가 받침 있는 한글 음절이 아니면 빈 값입니다.
     */
    public static Optional<String> withLastBatchimAsNextInitial(String query) {
        if (query.isEmpty()) {
            return Optional.empty();
        }
        char last = query.charAt(query.length() - 1);
        if (last < SYLLABLE_FIRST || last > SYLLABLE_LAST) {
            return Optional.empty();
        }
        int jong = (last - SYLLABLE_FIRST) % JONGSEONG_COUNT;
        if (jong == 0) {
            return Optional.empty();
        }
        char jongseong = JONGSEONG.charAt(jong - 1);
        String split = splitCompound(jongseong);
        char remaining;
        String moved;
        if (split == null) {
            remaining = 0;
            moved = String.valueOf(jongseong);
        } else {
            remaining = split.charAt(0);
            moved = split.substring(1);
        }
        char withoutJong = (char) (last - jong + (remaining == 0 ? 0 : JONGSEONG.indexOf(remaining) + 1));
        return Optional.of(query.substring(0, query.length() - 1) + withoutJong + moved);
    }

    /** 겹자음이면 두 자음, 아니면 null. 된소리(ㄲ · ㄸ · ㅃ · ㅆ · ㅉ)는 초성으로도 쓰이므로 풀지 않습니다 */
    private static String splitCompound(char c) {
        return switch (c) {
            case 'ㄳ' -> "ㄱㅅ";
            case 'ㄵ' -> "ㄴㅈ";
            case 'ㄶ' -> "ㄴㅎ";
            case 'ㄺ' -> "ㄹㄱ";
            case 'ㄻ' -> "ㄹㅁ";
            case 'ㄼ' -> "ㄹㅂ";
            case 'ㄽ' -> "ㄹㅅ";
            case 'ㄾ' -> "ㄹㅌ";
            case 'ㄿ' -> "ㄹㅍ";
            case 'ㅀ' -> "ㄹㅎ";
            case 'ㅄ' -> "ㅂㅅ";
            default -> null;
        };
    }
}
