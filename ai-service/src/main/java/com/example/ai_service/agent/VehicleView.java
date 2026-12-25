package com.example.ai_service.agent;

/** The fields of a fleet-service vehicle that the agent needs (extra JSON fields are ignored). */
public record VehicleView(Long id, String vin, String brand, String model, Integer year,
                          String fuelType, String engineCode, Integer currentMileage) {

    String label() {
        return brand + " " + model + " (id " + id + ")";
    }
}
