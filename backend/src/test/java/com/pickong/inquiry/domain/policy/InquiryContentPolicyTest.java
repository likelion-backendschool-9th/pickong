package com.pickong.inquiry.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pickong.common.error.BusinessException;
import org.junit.jupiter.api.Test;

class InquiryContentPolicyTest {

    @Test
    void stripsSurroundingWhitespace() {
        assertThat(InquiryContentPolicy.normalize("  도움이 필요해요 \n")).isEqualTo("도움이 필요해요");
    }

    @Test
    void rejectsNullAndBlank() {
        assertThatThrownBy(() -> InquiryContentPolicy.normalize(null)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> InquiryContentPolicy.normalize("   \n\t ")).isInstanceOf(BusinessException.class);
    }

    @Test
    void acceptsExactlyMaxLengthAndRejectsOneMore() {
        assertThat(InquiryContentPolicy.normalize("a".repeat(InquiryContentPolicy.MAX_LENGTH))).hasSize(2000);
        assertThatThrownBy(() -> InquiryContentPolicy.normalize("a".repeat(InquiryContentPolicy.MAX_LENGTH + 1)))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void countsCodePointsNotUtf16Units() {
        // 이모지는 UTF-16으로 두 칸이지만 한 글자로 센다
        assertThat(InquiryContentPolicy.normalize("😀".repeat(InquiryContentPolicy.MAX_LENGTH))).isNotEmpty();
        assertThatThrownBy(() -> InquiryContentPolicy.normalize("😀".repeat(InquiryContentPolicy.MAX_LENGTH + 1)))
                .isInstanceOf(BusinessException.class);
    }
}
