package com.example.proiect_tpd.mcp;

import com.example.proiect_tpd.dto.MaintenanceRecordRequestDto;
import com.example.proiect_tpd.dto.VehicleResponseDto;
import com.example.proiect_tpd.model.User;
import com.example.proiect_tpd.repository.UserRepository;
import com.example.proiect_tpd.security.JwtService;
import com.example.proiect_tpd.service.MaintenanceRecordService;
import com.example.proiect_tpd.service.VehicleService;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.mcp.McpToolUtils;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.format.TextStyle;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/**
 * The fleet tools, published over MCP. Any MCP client can discover and call them; our ai-service agent is one.
 *
 * The descriptions matter a lot: they are the only thing the model reads to decide WHEN to use a tool.
 *
 * Security: every call must carry the user's JWT (Authorization header). It is read from the MCP transport context,
 * checked, and turned into a User, so a tool only ever sees and changes that user's vehicles.
 *
 * Design choice for a small model: tools take the vehicle as the user names it ("Golf", an id, or nothing)
 * and resolve it here in Java, and accept dates like "next Friday". A 3B model invents ids and cannot do date math.
 */
@Component
public class FleetMcpTools {

    private static final String VEHICLE_PARAM = "Which vehicle: its brand or model as the user says it (for example "
            + "'Golf'), or its id. Leave empty if the user has only one vehicle.";

    private final JwtService jwtService;
    private final UserRepository userRepository;
    private final VehicleService vehicleService;
    private final MaintenanceRecordService maintenanceService;

    public FleetMcpTools(JwtService jwtService, UserRepository userRepository,
                         VehicleService vehicleService, MaintenanceRecordService maintenanceService) {
        this.jwtService = jwtService;
        this.userRepository = userRepository;
        this.vehicleService = vehicleService;
        this.maintenanceService = maintenanceService;
    }

    @Tool(description = "List the vehicles owned by the current user, with id, brand, model, year, fuel type, "
            + "engine code and current mileage. Use it when the user asks which cars they have.")
    public Object listMyVehicles(ToolContext context) {
        return run(context, vehicleService::getVehiclesByUser);
    }

    @Tool(description = "Get the maintenance history (past and scheduled service records) of one of the user's vehicles.")
    public Object getMaintenanceHistory(
            @ToolParam(description = VEHICLE_PARAM, required = false) String vehicle,
            ToolContext context) {
        return run(context, user -> maintenanceService.getRecordsForVehicle(findVehicle(user, vehicle).id(), user));
    }

    @Tool(description = "Update the current mileage (odometer, in km) of one of the user's vehicles. "
            + "Only use it when the user clearly states the new mileage.")
    public Object updateVehicleMileage(
            @ToolParam(description = VEHICLE_PARAM, required = false) String vehicle,
            @ToolParam(description = "The new mileage in km, a whole number") Integer newMileage,
            ToolContext context) {
        return run(context, user -> vehicleService.updateMileage(findVehicle(user, vehicle).id(), newMileage, user));
    }

    @Tool(description = "Book a service appointment for one of the user's vehicles. "
            + "Only use it when the user asks to book or schedule something.")
    public Object scheduleMaintenance(
            @ToolParam(description = VEHICLE_PARAM, required = false) String vehicle,
            @ToolParam(description = "Short title, for example 'Brake pads replacement'") String title,
            @ToolParam(description = "What has to be done and why") String description,
            @ToolParam(description = "Appointment date: yyyy-MM-dd, or the words the user used, for example "
                    + "'next Friday' or 'tomorrow'") String date,
            @ToolParam(description = "Urgency: LOW, MEDIUM or CRITICAL", required = false) String urgencyLevel,
            ToolContext context) {
        return run(context, user -> {
            VehicleResponseDto v = findVehicle(user, vehicle);
            LocalDate day = parseDate(date, LocalDate.now());
            String urgency = urgencyLevel == null ? "MEDIUM" : urgencyLevel.toUpperCase(Locale.ROOT);
            return maintenanceService.createMaintenanceRecord(new MaintenanceRecordRequestDto(
                    "SCHEDULED", title, description, "Booked by the AI assistant", urgency,
                    v.currentMileage(), null, day.atTime(9, 0), v.id()), user);
        });
    }

    /** Checks the caller, runs the action for that user, and turns errors into text the model can explain. */
    private Object run(ToolContext context, Function<User, Object> action) {
        try {
            return action.apply(currentUser(context));
        } catch (IllegalArgumentException | SecurityException e) {
            return "ERROR: " + e.getMessage();
        }
    }

    private User currentUser(ToolContext context) {
        String authorization = McpToolUtils.getMcpExchange(context)
                .map(exchange -> (String) exchange.transportContext().get(McpServerConfig.AUTHORIZATION))
                .orElse(null);
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            throw new SecurityException("not logged in, the user must log in first");
        }
        String token = authorization.substring(7);
        try {
            User user = userRepository.findByEmail(jwtService.extractUsername(token))
                    .orElseThrow(() -> new SecurityException("unknown user"));
            if (!jwtService.isTokenValid(token, user)) {
                throw new SecurityException("the session expired, the user must log in again");
            }
            return user;
        } catch (RuntimeException e) {
            if (e instanceof SecurityException se) {
                throw se;
            }
            throw new SecurityException("invalid login token");
        }
    }

    private VehicleResponseDto findVehicle(User user, String reference) {
        return resolveVehicle(vehicleService.getVehiclesByUser(user), reference);
    }

    /** Finds the user's vehicle from what the model passed: an id, a brand/model, or nothing when there is only one. */
    static VehicleResponseDto resolveVehicle(List<VehicleResponseDto> vehicles, String reference) {
        if (vehicles.isEmpty()) {
            throw new IllegalArgumentException("the user has no vehicles yet");
        }
        String ref = reference == null ? "" : reference.toLowerCase(Locale.ROOT)
                .replace("my ", "").replace("car", "").trim();
        if (ref.isEmpty()) {
            if (vehicles.size() == 1) {
                return vehicles.get(0);
            }
            throw new IllegalArgumentException("ask which vehicle, the user has: " + labels(vehicles));
        }
        List<VehicleResponseDto> matches = vehicles.stream()
                .filter(v -> String.valueOf(v.id()).equals(ref)
                        || (v.brand() + " " + v.model()).toLowerCase(Locale.ROOT).contains(ref)
                        || ref.contains(v.model().toLowerCase(Locale.ROOT))
                        || ref.contains(v.brand().toLowerCase(Locale.ROOT)))
                .toList();
        if (matches.size() == 1) {
            return matches.get(0);
        }
        if (matches.isEmpty() && vehicles.size() == 1) {
            return vehicles.get(0);
        }
        throw new IllegalArgumentException("could not tell which vehicle '" + reference + "' means, the user has: "
                + labels(vehicles));
    }

    /** Accepts yyyy-MM-dd, today, tomorrow, and weekday names ("Friday", "next Friday"). */
    static LocalDate parseDate(String text, LocalDate today) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("no date given, ask the user for the appointment date");
        }
        String t = text.toLowerCase(Locale.ROOT).trim();
        try {
            return LocalDate.parse(t);
        } catch (DateTimeParseException ignored) {
            // not an ISO date, try the words below
        }
        if (t.contains("tomorrow")) {
            return today.plusDays(1);
        }
        if (t.contains("today")) {
            return today;
        }
        for (DayOfWeek day : DayOfWeek.values()) {
            if (t.contains(day.getDisplayName(TextStyle.FULL, Locale.ENGLISH).toLowerCase(Locale.ROOT))) {
                return today.with(TemporalAdjusters.next(day));
            }
        }
        throw new IllegalArgumentException("could not understand the date '" + text + "', ask the user for a date");
    }

    private static String labels(List<VehicleResponseDto> vehicles) {
        return String.join(", ", vehicles.stream().map(v -> v.brand() + " " + v.model() + " (id " + v.id() + ")").toList());
    }
}
