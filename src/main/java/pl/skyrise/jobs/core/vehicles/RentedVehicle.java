package pl.skyrise.jobs.core.vehicles;

import java.util.UUID;

public record RentedVehicle(UUID playerId, String jobId, String rentalId, String vehicleUuid, String licensePlate) {
}
