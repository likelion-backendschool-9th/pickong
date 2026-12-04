package com.pickong.place.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class HangulQueryPolicyTest {

    @Test
    @DisplayName("겹자음은 자음 두 개로 풀고 나머지는 그대로 둔다")
    void splitCompoundConsonants() {
        assertThat(HangulQueryPolicy.splitCompoundConsonants("ㅅㅌㅄ")).isEqualTo("ㅅㅌㅂㅅ");
        assertThat(HangulQueryPolicy.splitCompoundConsonants("ㄳㄵㄶㄺㄻㄼㄽㄾㄿㅀ"))
                .isEqualTo("ㄱㅅㄴㅈㄴㅎㄹㄱㄹㅁㄹㅂㄹㅅㄹㅌㄹㅍㄹㅎ");
        assertThat(HangulQueryPolicy.splitCompoundConsonants("ㄲㅆ 스타벅스 abc")).isEqualTo("ㄲㅆ 스타벅스 abc");
    }

    @Test
    @DisplayName("마지막 글자의 받침을 다음 글자의 첫 자음으로 옮긴다")
    void movesLastBatchim() {
        assertThat(HangulQueryPolicy.withLastBatchimAsNextInitial("블룹")).hasValue("블루ㅂ");
        assertThat(HangulQueryPolicy.withLastBatchimAsNextInitial("올립")).hasValue("올리ㅂ");
        assertThat(HangulQueryPolicy.withLastBatchimAsNextInitial("스타벅")).hasValue("스타버ㄱ");
        assertThat(HangulQueryPolicy.withLastBatchimAsNextInitial("갔")).hasValue("가ㅆ");
    }

    @Test
    @DisplayName("겹받침은 뒤 자음만 옮긴다")
    void movesSecondOfCompoundBatchim() {
        assertThat(HangulQueryPolicy.withLastBatchimAsNextInitial("읽")).hasValue("일ㄱ");
        assertThat(HangulQueryPolicy.withLastBatchimAsNextInitial("없")).hasValue("업ㅅ");
        assertThat(HangulQueryPolicy.withLastBatchimAsNextInitial("앉")).hasValue("안ㅈ");
    }

    @Test
    @DisplayName("마지막 글자가 받침 없는 음절 · 자음 · 한글이 아니면 빈 값")
    void noBatchim() {
        assertThat(HangulQueryPolicy.withLastBatchimAsNextInitial("스타")).isEmpty();
        assertThat(HangulQueryPolicy.withLastBatchimAsNextInitial("ㅅㅌㅂ")).isEmpty();
        assertThat(HangulQueryPolicy.withLastBatchimAsNextInitial("cafe")).isEmpty();
        assertThat(HangulQueryPolicy.withLastBatchimAsNextInitial("")).isEmpty();
    }
}
