package com.pickong.placeimport.domain.policy;

import java.util.regex.Pattern;

/**
 * LLM에 넘기기 전 본문 정리: 보이지 않는 문자 · 겹친 공백 · 빈 줄을 줄이고 길이 상한까지만 남깁니다(비용 상한, blueprint 5.3.3).
 * 제목이 있으면 맨 앞에 붙입니다.
 */
public final class ContentNormalizer {

    /** 이보다 짧으면(공백 제외) 본문이 없는 것으로 봅니다. 로그인 화면 · JS로만 그리는 페이지가 여기에 걸립니다. */
    public static final int MIN_MEANINGFUL_LENGTH = 10;

    private static final Pattern INVISIBLE = Pattern.compile("[\\u200B-\\u200D\\u2060\\uFEFF]");
    private static final Pattern HORIZONTAL_SPACE = Pattern.compile("[\\t\\x0B\\f\\u00A0\\u2000-\\u200A\\u202F\\u205F\\u3000 ]+");
    private static final Pattern BLANK_LINES = Pattern.compile("\\n{3,}");

    private ContentNormalizer() {
    }

    /**
     * @param title     글 제목. 없으면 null
     * @param maxLength 남길 최대 글자 수(UTF-16 단위). 넘으면 앞에서부터 자릅니다
     */
    public static String normalize(String title, String body, int maxLength) {
        String cleanBody = clean(body);
        String cleanTitle = clean(title);
        String text = cleanTitle.isEmpty() || cleanBody.startsWith(cleanTitle)
                ? cleanBody
                : cleanTitle + "\n\n" + cleanBody;
        return cut(text.strip(), maxLength);
    }

    public static boolean isMeaningful(String text) {
        return text != null && TextKeys.length(TextKeys.key(text)) >= MIN_MEANINGFUL_LENGTH;
    }

    private static String clean(String text) {
        if (text == null) {
            return "";
        }
        String unified = INVISIBLE.matcher(text.replace("\r\n", "\n").replace('\r', '\n')).replaceAll("");
        StringBuilder lines = new StringBuilder(unified.length());
        for (String line : unified.split("\n", -1)) {
            lines.append(HORIZONTAL_SPACE.matcher(line).replaceAll(" ").strip()).append('\n');
        }
        return BLANK_LINES.matcher(lines).replaceAll("\n\n").strip();
    }

    private static String cut(String text, int maxLength) {
        if (text.length() <= maxLength) {
            return text;
        }
        int end = maxLength;
        // 이모지 같은 두 칸짜리 문자를 반으로 자르지 않습니다.
        if (Character.isLowSurrogate(text.charAt(end)) && Character.isHighSurrogate(text.charAt(end - 1))) {
            end--;
        }
        return text.substring(0, end);
    }
}
