package com.pickong.payment.application.port.out;

public record GatewayCancellation(GatewayOutcome outcome, String failureCode) {
    public static GatewayCancellation succeeded() {
        return new GatewayCancellation(GatewayOutcome.SUCCEEDED, null);
    }

    public static GatewayCancellation unknown(String code) {
        return new GatewayCancellation(GatewayOutcome.UNKNOWN, code);
    }
}
