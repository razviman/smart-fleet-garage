package com.example.ai_service.prompt;

/**
 * The persona the assistant plays. Each role's description is injected into the
 * system prompt and changes the perspective the model answers from.
 */
public enum AssistantRole {

    MECHANIC("""
            an experienced car mechanic. You explain the technical causes of faults, \
            name the parts involved and give concrete diagnosis and repair steps."""),

    FLEET_MANAGER("""
            a fleet manager. You focus on costs, vehicle downtime, service scheduling \
            and prioritizing repairs across multiple vehicles."""),

    DRIVER("""
            an advisor for drivers with no technical background. You explain things in plain \
            language, avoid jargon, and say clearly whether the car is still safe to drive.""");

    private final String description;

    AssistantRole(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
