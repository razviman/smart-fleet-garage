package com.example.ai_service.agent;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.List;
import java.util.Map;

/**
 * HTTP client for fleet-service: this is where the two microservices talk to each other.
 * Every call carries the user's own JWT, so fleet-service applies its normal security:
 * the agent can only see and change the vehicles of the user who is chatting.
 * Errors are returned as text instead of thrown, so the model can explain them to the user.
 */
@Component
public class FleetServiceClient {

    private final RestClient restClient;

    public FleetServiceClient(@Value("${fleet.service.url:http://localhost:8081}") String fleetServiceUrl) {
        this.restClient = RestClient.builder().baseUrl(fleetServiceUrl).build();
    }

    // typed version, used to resolve "my Golf" to a vehicle id. Throws on errors.
    public List<VehicleView> findMyVehicles(String token) {
        VehicleView[] vehicles = restClient.get().uri("/api/vehicles")
                .header(HttpHeaders.AUTHORIZATION, token)
                .retrieve().body(VehicleView[].class);
        return vehicles == null ? List.of() : List.of(vehicles);
    }

    public String getMyVehicles(String token) {
        return call(() -> restClient.get().uri("/api/vehicles")
                .header(HttpHeaders.AUTHORIZATION, token)
                .retrieve().body(String.class));
    }

    public String getMaintenanceHistory(String token, Long vehicleId) {
        return call(() -> restClient.get().uri("/api/maintenance-records?vehicleId={id}", vehicleId)
                .header(HttpHeaders.AUTHORIZATION, token)
                .retrieve().body(String.class));
    }

    public String updateMileage(String token, Long vehicleId, Integer mileage) {
        return call(() -> restClient.patch().uri("/api/vehicles/{id}/mileage?mileage={km}", vehicleId, mileage)
                .header(HttpHeaders.AUTHORIZATION, token)
                .retrieve().body(String.class));
    }

    public String createMaintenanceRecord(String token, Map<String, Object> record) {
        return call(() -> restClient.post().uri("/api/maintenance-records")
                .header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON)
                .body(record)
                .retrieve().body(String.class));
    }

    private String call(java.util.function.Supplier<String> request) {
        try {
            return request.get();
        } catch (RestClientResponseException e) {
            return "ERROR from fleet-service (HTTP " + e.getStatusCode().value() + "): " + e.getResponseBodyAsString();
        } catch (Exception e) {
            return "ERROR: fleet-service is not reachable (" + e.getMessage() + ")";
        }
    }
}
