package com.example.ai_service.agent;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.format.TextStyle;
import java.time.temporal.TemporalAdjusters;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The agent's tools. Spring AI turns every @Tool method into a JSON schema (name, description, parameters)
 * and sends it to the model with the question. The model does not run code: it only answers
 * "please call getMaintenanceHistory with vehicle='Golf'". Spring AI then runs the method, sends the result
 * back to the model, and the model writes the final answer from it. That loop is "tool calling".
 *
 * The descriptions matter a lot: they are the only thing the model reads to decide WHEN to use a tool.
 *
 * Design choice for a small model: tools take the vehicle as the user names it ("Golf", "my car", an id)
 * and resolve it in Java. A 3B model is bad at chaining calls (first list, then reuse the id) and tends
 * to invent ids, so we move that step out of the model.
 *
 * ToolContext carries data the model must NOT see or invent, here the user's JWT.
 */
@Component
public class FleetTools {

    public static final String TOKEN = "authToken";
    public static final String CALL_LOG = "toolCalls";

    private static final String VEHICLE_PARAM = "Which vehicle: its brand or model as the user says it (for example "
            + "'Golf'), or its id. Leave empty if the user has only one vehicle.";

    private final FleetServiceClient fleetService;

    public FleetTools(FleetServiceClient fleetService) {
        this.fleetService = fleetService;
    }

    @Tool(description = "List the vehicles owned by the current user, with id, brand, model, year, fuel type, "
            + "engine code and current mileage. Use it when the user asks which cars they have.")
    public String listMyVehicles(ToolContext context) {
        log(context, "listMyVehicles()");
        return fleetService.getMyVehicles(token(context));
    }

    @Tool(description = "Get the maintenance history (past and scheduled service records) of one of the user's vehicles.")
    public String getMaintenanceHistory(
            @ToolParam(description = VEHICLE_PARAM, required = false) String vehicle,
            ToolContext context) {
        log(context, "getMaintenanceHistory(vehicle=" + vehicle + ")");
        return withVehicle(context, vehicle, v -> fleetService.getMaintenanceHistory(token(context), v.id()));
    }

    @Tool(description = "Update the current mileage (odometer, in km) of one of the user's vehicles. "
            + "Only use it when the user clearly states the new mileage.")
    public String updateVehicleMileage(
            @ToolParam(description = VEHICLE_PARAM, required = false) String vehicle,
            @ToolParam(description = "The new mileage in km, a whole number") Integer newMileage,
            ToolContext context) {
        log(context, "updateVehicleMileage(vehicle=" + vehicle + ", newMileage=" + newMileage + ")");
        return withVehicle(context, vehicle, v -> fleetService.updateMileage(token(context), v.id(), newMileage));
    }

    @Tool(description = "Book a service appointment for one of the user's vehicles. "
            + "Only use it when the user asks to book or schedule something.")
    public String scheduleMaintenance(
            @ToolParam(description = VEHICLE_PARAM, required = false) String vehicle,
            @ToolParam(description = "Short title, for example 'Brake pads replacement'") String title,
            @ToolParam(description = "What has to be done and why") String description,
            @ToolParam(description = "Appointment date: yyyy-MM-dd, or the words the user used, for example 'next Friday' or 'tomorrow'") String date,
            @ToolParam(description = "Urgency: LOW, MEDIUM or CRITICAL", required = false) String urgencyLevel,
            ToolContext context) {
        log(context, "scheduleMaintenance(vehicle=" + vehicle + ", date=" + date + ", title=" + title + ")");
        LocalDate day;
        try {
            day = parseDate(date, LocalDate.now());
        } catch (IllegalArgumentException e) {
            return "ERROR: " + e.getMessage();
        }
        return withVehicle(context, vehicle, v -> {
            Map<String, Object> record = new LinkedHashMap<>();
            record.put("vehicleId", v.id());
            record.put("title", title);
            record.put("description", description);
            record.put("status", "SCHEDULED");
            record.put("urgencyLevel", urgencyLevel == null ? "MEDIUM" : urgencyLevel.toUpperCase(Locale.ROOT));
            record.put("date", day + "T09:00:00");
            record.put("mileageAtMaintenance", v.currentMileage());
            record.put("aiDiagnosticNote", "Booked by the AI assistant");
            return fleetService.createMaintenanceRecord(token(context), record);
        });
    }

    /**
     * Small models are bad at date arithmetic, so "next Friday" is turned into a date here, in Java.
     * Accepts yyyy-MM-dd, today, tomorrow, and weekday names ("Friday", "next Friday").
     */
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

    /** Finds the user's vehicle from what the model passed: an id, a brand/model, or nothing when there is only one. */
    static VehicleView resolveVehicle(List<VehicleView> vehicles, String reference) {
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
        List<VehicleView> matches = vehicles.stream()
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

    private String withVehicle(ToolContext context, String reference, java.util.function.Function<VehicleView, String> action) {
        try {
            VehicleView vehicle = resolveVehicle(fleetService.findMyVehicles(token(context)), reference);
            return "Vehicle: " + vehicle.label() + "\n" + action.apply(vehicle);
        } catch (IllegalArgumentException e) {
            return "ERROR: " + e.getMessage();
        } catch (Exception e) {
            return "ERROR: fleet-service is not reachable (" + e.getMessage() + ")";
        }
    }

    private static String labels(List<VehicleView> vehicles) {
        return String.join(", ", vehicles.stream().map(VehicleView::label).toList());
    }

    private static String token(ToolContext context) {
        return (String) context.getContext().get(TOKEN);
    }

    // remembers which tools ran, so the UI can show them under the answer
    @SuppressWarnings("unchecked")
    private static void log(ToolContext context, String call) {
        Object calls = context.getContext().get(CALL_LOG);
        if (calls instanceof List<?> list) {
            ((List<String>) list).add(call);
        }
    }
}
