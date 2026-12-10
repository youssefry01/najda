package com.najda.backend.device.security;

import java.util.Optional;

/** Finds a device by the id printed on it. Implemented over the database; a plain map in tests. */
@FunctionalInterface
public interface DeviceDirectory {
    Optional<DeviceCredentials> find(String publicId);
}