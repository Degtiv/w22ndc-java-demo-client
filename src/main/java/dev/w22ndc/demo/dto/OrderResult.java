package dev.w22ndc.demo.dto;

import java.io.IOException;

public record OrderResult(long orderId, String outcome, long tick, Long pileId) {
    public OrderResult require(String expected) throws IOException {
        if (!expected.equals(outcome)) throw new IOException("Order " + orderId + ": expected " + expected + ", got " + outcome);
        return this;
    }
}
