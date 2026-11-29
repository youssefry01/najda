package com.najda.backend.device.repository;

import com.najda.backend.device.model.Device;
import com.najda.backend.device.model.DeviceStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DeviceRepository extends JpaRepository<Device, Long> {

    Optional<Device> findByPublicId(String publicId);

    List<Device> findByResponsibleUserId(Long responsibleUserId);

    List<Device> findByStatus(DeviceStatus status);
}