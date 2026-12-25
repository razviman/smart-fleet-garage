package com.example.ai_service.config;

public final class ChatDefaults {

    // what the model is told when the request does not say which car the user drives
    public static final String UNKNOWN_VEHICLE =
            "unknown. If the answer depends on the vehicle, ask the user for brand, model, year and engine.";

    private ChatDefaults() {
    }
}
