package com.campusmarket.common.ai;

public interface AiGateway {
    enum Availability {
        AVAILABLE, UNCONFIGURED, RATE_LIMITED, CIRCUIT_OPEN, PROBE_IN_PROGRESS
    }

    /** Local configuration and runtime protection state. Does not contact the provider. */
    Availability availability(String capability);
    AiResponse complete(String capability, AiRequest request);
}
