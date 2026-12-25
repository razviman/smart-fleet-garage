package com.example.proiect_tpd.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.example.proiect_tpd.dto.MaintenanceRecordRequestDto;
import com.example.proiect_tpd.dto.MaintenanceRecordResponseDto;
import com.example.proiect_tpd.model.User;
import com.example.proiect_tpd.service.MaintenanceRecordService;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;

@RestController
@RequestMapping("/api/maintenance-records")
@SecurityRequirement(name = "bearerAuth")
public class MaintenanceRecordController {

    private final MaintenanceRecordService maintenanceRecordService;

    public MaintenanceRecordController(MaintenanceRecordService maintenanceRecordService) {
        this.maintenanceRecordService = maintenanceRecordService;
    }

    @PostMapping
    public ResponseEntity<MaintenanceRecordResponseDto> createMaintenanceRecord(
        @RequestBody MaintenanceRecordRequestDto request,
        @AuthenticationPrincipal User currentUser) {
        MaintenanceRecordResponseDto response = maintenanceRecordService.createMaintenanceRecord(request, currentUser);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    // GET /api/maintenance-records?vehicleId=1 -> history of that vehicle, newest first
    @GetMapping
    public ResponseEntity<List<MaintenanceRecordResponseDto>> getRecordsForVehicle(
        @RequestParam Long vehicleId,
        @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(maintenanceRecordService.getRecordsForVehicle(vehicleId, currentUser));
    }
}
