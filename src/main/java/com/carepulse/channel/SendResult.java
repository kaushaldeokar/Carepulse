package com.carepulse.channel;

public record SendResult(boolean success, String providerMessageId, String error) {

    public static SendResult ok(String providerMessageId) {
        return new SendResult(true, providerMessageId, null);
    }

    public static SendResult failed(String error) {
        return new SendResult(false, null, error);
    }
}
