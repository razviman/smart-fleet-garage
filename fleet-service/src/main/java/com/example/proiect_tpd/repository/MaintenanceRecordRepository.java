package com.example.proiect_tpd.repository;

import com.example.proiect_tpd.model.MaintenanceRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MaintenanceRecordRepository extends JpaRepository<MaintenanceRecord, Long> {

    // newest first, used by the vehicle history screen
    List<MaintenanceRecord> findByVehicleIdOrderByServiceDateDesc(Long vehicleId);
}
