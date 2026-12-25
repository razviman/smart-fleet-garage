package com.example.ai_service.agent;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.model.ToolContext;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * The tools are tested without the model and without fleet-service: FleetServiceClient is a Mockito mock.
 */
class FleetToolsTest {

    private static final VehicleView GOLF = new VehicleView(2L, "WVW1", "Volkswagen", "Golf VI", 2010, "DIESEL", "1.9 TDI", 214500);
    private static final VehicleView LOGAN = new VehicleView(5L, "UU1", "Dacia", "Logan", 2021, "PETROL", "1.0 TCe", 40000);

    private FleetServiceClient fleetService;
    private FleetTools tools;
    private List<String> callLog;
    private ToolContext context;

    @BeforeEach
    void setUp() {
        fleetService = mock(FleetServiceClient.class);
        tools = new FleetTools(fleetService);
        callLog = new ArrayList<>();
        context = new ToolContext(Map.of(FleetTools.TOKEN, "Bearer user-jwt", FleetTools.CALL_LOG, callLog));
        when(fleetService.findMyVehicles("Bearer user-jwt")).thenReturn(List.of(GOLF, LOGAN));
    }

    @Test
    void listMyVehiclesForwardsTheUsersTokenAndLogsTheCall() {
        when(fleetService.getMyVehicles("Bearer user-jwt")).thenReturn("[{\"id\":2,\"brand\":\"Volkswagen\"}]");

        assertThat(tools.listMyVehicles(context)).contains("Volkswagen");
        verify(fleetService).getMyVehicles("Bearer user-jwt");
        assertThat(callLog).containsExactly("listMyVehicles()");
    }

    @Test
    void vehicleIsResolvedFromWhatTheUserSays() {
        assertThat(FleetTools.resolveVehicle(List.of(GOLF, LOGAN), "my Golf")).isEqualTo(GOLF);
        assertThat(FleetTools.resolveVehicle(List.of(GOLF, LOGAN), "5")).isEqualTo(LOGAN);
        assertThat(FleetTools.resolveVehicle(List.of(GOLF), null)).isEqualTo(GOLF);
        assertThatThrownBy(() -> FleetTools.resolveVehicle(List.of(GOLF, LOGAN), ""))
                .hasMessageContaining("ask which vehicle");
    }

    @Test
    @SuppressWarnings("unchecked")
    void scheduleMaintenanceCreatesAScheduledRecordForTheResolvedVehicle() {
        when(fleetService.createMaintenanceRecord(eq("Bearer user-jwt"), anyMap())).thenReturn("{\"id\":10}");

        tools.scheduleMaintenance("Golf", "Brake pads", "Pads squeal", "2027-01-08", "medium", context);

        ArgumentCaptor<Map<String, Object>> record = ArgumentCaptor.forClass(Map.class);
        verify(fleetService).createMaintenanceRecord(eq("Bearer user-jwt"), record.capture());
        assertThat(record.getValue())
                .containsEntry("vehicleId", 2L)
                .containsEntry("status", "SCHEDULED")
                .containsEntry("urgencyLevel", "MEDIUM")
                .containsEntry("date", "2027-01-08T09:00:00")
                .containsEntry("mileageAtMaintenance", 214500);
    }

    @Test
    void errorsFromFleetServiceAreReturnedToTheModelAsText() {
        when(fleetService.updateMileage("Bearer user-jwt", 2L, 100))
                .thenReturn("ERROR from fleet-service (HTTP 400): New mileage must be at least the current mileage");

        assertThat(tools.updateVehicleMileage("Golf", 100, context)).contains("ERROR");
        assertThat(callLog).containsExactly("updateVehicleMileage(vehicle=Golf, newMileage=100)");
    }

    @Test
    void relativeDatesAreTurnedIntoRealDates() {
        java.time.LocalDate christmas = java.time.LocalDate.of(2026, 12, 25); // a Friday
        assertThat(FleetTools.parseDate("next Friday", christmas)).isEqualTo("2027-01-01");
        assertThat(FleetTools.parseDate("tomorrow", christmas)).isEqualTo("2026-12-26");
        assertThat(FleetTools.parseDate("2027-02-03", christmas)).isEqualTo("2027-02-03");
        assertThatThrownBy(() -> FleetTools.parseDate(null, christmas)).hasMessageContaining("ask the user");
    }
}
