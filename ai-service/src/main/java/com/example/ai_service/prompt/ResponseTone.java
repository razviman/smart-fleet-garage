package com.example.ai_service.prompt;

/**
 * The style of the answer. The role decides WHAT the assistant says, the tone decides HOW.
 */
public enum ResponseTone {

    FORMAL("Use a professional, formal tone."),
    FRIENDLY("Use a warm, friendly and casual tone."),
    CONCISE("Answer as briefly as possible: at most 3 sentences or 3 bullet points, no introduction.");

    private final String instruction;

    ResponseTone(String instruction) {
        this.instruction = instruction;
    }

    public String getInstruction() {
        return instruction;
    }
}
