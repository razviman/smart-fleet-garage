package com.example.proiect_tpd.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.proiect_tpd.dto.MaintenanceRecordRequestDto;
import com.example.proiect_tpd.dto.MaintenanceRecordResponseDto;
import com.example.proiect_tpd.model.MaintenanceRecord;
import com.example.proiect_tpd.model.User;
import com.example.proiect_tpd.model.Vehicle;
import com.example.proiect_tpd.repository.MaintenanceRecordRepository;
import com.example.proiect_tpd.repository.VehicleRepository;

@Service
public class MaintenanceRecordService {

    private final MaintenanceRecordRepository maintenanceRecordRepository;
    private final VehicleRepository vehicleRepository;

    public MaintenanceRecordService(MaintenanceRecordRepository maintenanceRecordRepository, VehicleRepository vehicleRepository) {
        this.maintenanceRecordRepository = maintenanceRecordRepository;
        this.vehicleRepository = vehicleRepository;
    }

    @Transactional 
    public MaintenanceRecordResponseDto createMaintenanceRecord(MaintenanceRecordRequestDto request, User currentUser) {
        // the vehicle must exist and belong to the logged-in user (before: orElse(null) -> error 500, and no owner check)
        Vehicle vehicle = findOwnedVehicle(request.vehicleId(), currentUser);
        MaintenanceRecord maintenanceRecord = new MaintenanceRecord();
        maintenanceRecord.setStatus(request.status());
        maintenanceRecord.setTitle(request.title());
        maintenanceRecord.setDescription(request.description());
        maintenanceRecord.setAiDiagnosticNote(request.aiDiagnosticNote());
        maintenanceRecord.setUrgencyLevel(request.urgencyLevel());
        maintenanceRecord.setMileageAtMaintenance(request.mileageAtMaintenance());
        maintenanceRecord.setCost(request.cost());
        maintenanceRecord.setServiceDate(request.date());
        maintenanceRecord.setVehicle(vehicle);

        MaintenanceRecord savedRecord = maintenanceRecordRepository.save(maintenanceRecord);

        return mapToResponseDto(savedRecord);
    }


    // maintenance history of one vehicle; only its owner may read it
    @Transactional(readOnly = true)
    public List<MaintenanceRecordResponseDto> getRecordsForVehicle(Long vehicleId, User currentUser) {
        findOwnedVehicle(vehicleId, currentUser);
        return maintenanceRecordRepository.findByVehicleIdOrderByServiceDateDesc(vehicleId).stream()
                .map(this::mapToResponseDto)
                .toList();
    }

    // "not found" also for other users' vehicles, so nobody can probe which ids exist
    private Vehicle findOwnedVehicle(Long vehicleId, User currentUser) {
        if (vehicleId == null) {
            throw new IllegalArgumentException("vehicleId is required");
        }
        return vehicleRepository.findById(vehicleId)
                .filter(v -> v.getUser().getId().equals(currentUser.getId()))
                .orElseThrow(() -> new IllegalArgumentException("Vehicle not found: " + vehicleId));
    }

    private MaintenanceRecordResponseDto mapToResponseDto(MaintenanceRecord maintenanceRecord) {
        return new MaintenanceRecordResponseDto(
            maintenanceRecord.getId(),
            maintenanceRecord.getStatus(),
            maintenanceRecord.getTitle(),
            maintenanceRecord.getDescription(),
            maintenanceRecord.getAiDiagnosticNote(),
            maintenanceRecord.getUrgencyLevel(),
            maintenanceRecord.getMileageAtMaintenance(),
            maintenanceRecord.getCost(),
            maintenanceRecord.getServiceDate(),
            maintenanceRecord.getVehicle().getId()
        );
    }
    
}
