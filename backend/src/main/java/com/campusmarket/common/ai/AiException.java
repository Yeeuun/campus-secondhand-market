package com.campusmarket.common.ai;

public final class AiException extends RuntimeException {
    public enum Code {
        UNCONFIGURED, INVALID_REQUEST, RATE_LIMITED, CIRCUIT_OPEN,
        TIMEOUT, NETWORK, PROVIDER_ERROR, INVALID_RESPONSE, MODEL_FINISH_ERROR
    }

    private final Code code;
    public AiException(Code code) {
        super("AI gateway: " + code.name());
        this.code = code;
    }
    public Code code() { return code; }
}
