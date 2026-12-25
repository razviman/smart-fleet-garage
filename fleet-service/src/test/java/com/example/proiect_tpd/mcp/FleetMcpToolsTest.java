package com.example.proiect_tpd.mcp;

import com.example.proiect_tpd.dto.MaintenanceRecordRequestDto;
import com.example.proiect_tpd.dto.VehicleResponseDto;
import com.example.proiect_tpd.model.User;
import com.example.proiect_tpd.repository.UserRepository;
import com.example.proiect_tpd.security.JwtService;
import com.example.proiect_tpd.service.MaintenanceRecordService;
import com.example.proiect_tpd.service.VehicleService;
import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.server.McpSyncServerExchange;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.mcp.McpToolUtils;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** The MCP tools, tested with Mockito mocks instead of the database, the JWT library and a real MCP connection. */
class FleetMcpToolsTest {

    private static final VehicleResponseDto GOLF = new VehicleResponseDto(2L, "WVW1", "Volkswagen", "Golf VI", "Silver",
            2010, "DIESEL", "1.9 TDI", 214500, 1L, "Demo");
    private static final VehicleResponseDto LOGAN = new VehicleResponseDto(5L, "UU1", "Dacia", "Logan", "White",
            2021, "PETROL", "1.0 TCe", 40000, 1L, "Demo");

    private JwtService jwtService;
    private VehicleService vehicleService;
    private MaintenanceRecordService maintenanceService;
    private FleetMcpTools tools;
    private User user;

    @BeforeEach
    void setUp() {
        jwtService = mock(JwtService.class);
        UserRepository userRepository = mock(UserRepository.class);
        vehicleService = mock(VehicleService.class);
        maintenanceService = mock(MaintenanceRecordService.class);
        tools = new FleetMcpTools(jwtService, userRepository, vehicleService, maintenanceService);

        user = new User();
        when(jwtService.extractUsername("good-jwt")).thenReturn("demo@fleet.test");
        when(userRepository.findByEmail("demo@fleet.test")).thenReturn(Optional.of(user));
        when(jwtService.isTokenValid("good-jwt", user)).thenReturn(true);
        when(vehicleService.getVehiclesByUser(user)).thenReturn(List.of(GOLF, LOGAN));
    }

    /** What the MCP server gives a tool: the exchange, whose transport context holds the caller's header. */
    private static ToolContext mcpCallWith(String authorization) {
        McpSyncServerExchange exchange = mock(McpSyncServerExchange.class);
        when(exchange.transportContext()).thenReturn(authorization == null ? McpTransportContext.EMPTY
                : McpTransportContext.create(Map.of(McpServerConfig.AUTHORIZATION, authorization)));
        return new ToolContext(Map.of(McpToolUtils.TOOL_CONTEXT_MCP_EXCHANGE_KEY, exchange));
    }

    @Test
    void listMyVehiclesReturnsTheVehiclesOfTheUserInTheToken() {
        assertThat(tools.listMyVehicles(mcpCallWith("Bearer good-jwt"))).isEqualTo(List.of(GOLF, LOGAN));
    }

    @Test
    void callWithoutTokenIsRefusedAndTouchesNoData() {
        assertThat(tools.listMyVehicles(mcpCallWith(null))).asString().startsWith("ERROR: not logged in");
        verifyNoInteractions(vehicleService);
    }

    @Test
    void callWithInvalidTokenIsRefused() {
        when(jwtService.extractUsername("forged")).thenThrow(new RuntimeException("bad signature"));

        assertThat(tools.listMyVehicles(mcpCallWith("Bearer forged"))).isEqualTo("ERROR: invalid login token");
        verifyNoInteractions(vehicleService);
    }

    @Test
    void vehicleIsResolvedFromWhatTheUserSays() {
        assertThat(FleetMcpTools.resolveVehicle(List.of(GOLF, LOGAN), "my Golf")).isEqualTo(GOLF);
        assertThat(FleetMcpTools.resolveVehicle(List.of(GOLF, LOGAN), "5")).isEqualTo(LOGAN);
        assertThat(FleetMcpTools.resolveVehicle(List.of(GOLF), null)).isEqualTo(GOLF);
        assertThatThrownBy(() -> FleetMcpTools.resolveVehicle(List.of(GOLF, LOGAN), ""))
                .hasMessageContaining("ask which vehicle");
    }

    @Test
    void relativeDatesAreTurnedIntoRealDates() {
        LocalDate christmas = LocalDate.of(2026, 12, 25); // a Friday
        assertThat(FleetMcpTools.parseDate("next Friday", christmas)).isEqualTo("2027-01-01");
        assertThat(FleetMcpTools.parseDate("tomorrow", christmas)).isEqualTo("2026-12-26");
        assertThat(FleetMcpTools.parseDate("2027-02-03", christmas)).isEqualTo("2027-02-03");
        assertThatThrownBy(() -> FleetMcpTools.parseDate(null, christmas)).hasMessageContaining("ask the user");
    }

    @Test
    void scheduleMaintenanceCreatesAScheduledRecordForTheResolvedVehicle() {
        tools.scheduleMaintenance("Golf", "Brake pads", "Pads squeal", "2027-01-08", "medium",
                mcpCallWith("Bearer good-jwt"));

        ArgumentCaptor<MaintenanceRecordRequestDto> record = ArgumentCaptor.forClass(MaintenanceRecordRequestDto.class);
        verify(maintenanceService).createMaintenanceRecord(record.capture(), eq(user));
        assertThat(record.getValue().vehicleId()).isEqualTo(2L);
        assertThat(record.getValue().status()).isEqualTo("SCHEDULED");
        assertThat(record.getValue().urgencyLevel()).isEqualTo("MEDIUM");
        assertThat(record.getValue().date()).isEqualTo("2027-01-08T09:00");
        assertThat(record.getValue().mileageAtMaintenance()).isEqualTo(214500);
    }

    @Test
    void businessErrorsAreReturnedToTheModelAsText() {
        when(vehicleService.updateMileage(eq(2L), eq(100), any()))
                .thenThrow(new IllegalArgumentException("New mileage must be at least the current mileage (214500 km)"));

        assertThat(tools.updateVehicleMileage("Golf", 100, mcpCallWith("Bearer good-jwt")))
                .isEqualTo("ERROR: New mileage must be at least the current mileage (214500 km)");
    }
}
