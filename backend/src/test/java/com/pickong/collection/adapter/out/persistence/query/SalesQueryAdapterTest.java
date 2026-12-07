package com.pickong.collection.adapter.out.persistence.query;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SalesQueryAdapterTest {

    @Test
    void issueTypeUsesTheCodeBeforeThePurchaseRow() {
        assertThat(SalesQueryAdapter.issueType("APPROVED", "CANCEL_NOT_FULL", true, false)).isEqualTo("PG_MISMATCH");
        assertThat(SalesQueryAdapter.issueType("APPROVED", "PG_RESPONSE_MISMATCH", true, true)).isEqualTo("PG_MISMATCH");
        assertThat(SalesQueryAdapter.issueType("APPROVED", "INQUIRY_MISMATCH", true, false)).isEqualTo("AMOUNT_MISMATCH");
        assertThat(SalesQueryAdapter.issueType("APPROVED", "WEBHOOK_INQUIRY_MISMATCH", false, false)).isEqualTo("AMOUNT_MISMATCH");
        assertThat(SalesQueryAdapter.issueType("APPROVED", null, true, true)).isEqualTo("AMOUNT_MISMATCH");
        assertThat(SalesQueryAdapter.issueType("APPROVING", "INQUIRY_UNRESOLVED", false, false)).isEqualTo("STUCK_APPROVING");
        assertThat(SalesQueryAdapter.issueType("APPROVED", null, false, false)).isEqualTo("MISSING_PURCHASE");
        assertThat(SalesQueryAdapter.issueType("FAILED", null, false, false)).isNull();
    }
}
