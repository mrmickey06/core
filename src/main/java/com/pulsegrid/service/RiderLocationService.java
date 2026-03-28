package com.pulsegrid.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.pulsegrid.dto.RiderLocationDto;
import com.pulsegrid.entity.OrderRequest;
import com.pulsegrid.entity.RiderLocation;
import com.pulsegrid.entity.User;
import com.pulsegrid.repository.OrderRequestRepository;
import com.pulsegrid.repository.RiderLocationRepository;
import com.pulsegrid.repository.UserRepository;

@Service
public class RiderLocationService {

    private final RiderLocationRepository riderLocationRepository;
    private final UserRepository userRepository;
    private final OrderRequestRepository orderRequestRepository;
    private final SimpMessagingTemplate messagingTemplate;

    public RiderLocationService(
            RiderLocationRepository riderLocationRepository,
            UserRepository userRepository,
            OrderRequestRepository orderRequestRepository,
            SimpMessagingTemplate messagingTemplate) {
        this.riderLocationRepository = riderLocationRepository;
        this.userRepository = userRepository;
        this.orderRequestRepository = orderRequestRepository;
        this.messagingTemplate = messagingTemplate;
    }

    @Transactional
    public void updateRiderLocation(RiderLocationDto dto) {
        Long riderId = Long.parseLong(dto.getRiderId());
        Optional<User> riderOpt = userRepository.findById(riderId);

        if (riderOpt.isEmpty()) {
            return;
        }

        User rider = riderOpt.get();
        RiderLocation location = riderLocationRepository.findByRider(rider)
                .orElseGet(() -> {
                    RiderLocation newLoc = new RiderLocation();
                    newLoc.setRider(rider);
                    return newLoc;
                });

        location.setLatitude(dto.getLatitude());
        location.setLongitude(dto.getLongitude());
        location.setLastUpdated(LocalDateTime.now());
        location.setOnline(true);

        riderLocationRepository.save(location);

        // Update the DTO with current busy status before broadcasting
        dto.setBusy(location.isBusy());

        // Broadcast to facilities
        messagingTemplate.convertAndSend("/topic/nearby-riders", dto);
        messagingTemplate.convertAndSend("/topic/global-riders", dto);

        // If rider is on active delivery, broadcast to order-specific topic
        if (location.getCurrentOrder() != null) {
            Long orderId = location.getCurrentOrder().getId();
            messagingTemplate.convertAndSend("/topic/order/" + orderId + "/tracking", dto);
        }
    }

    @Transactional
    public void markRiderOnline(Long riderId, Double latitude, Double longitude) {
        Optional<User> riderOpt = userRepository.findById(riderId);
        if (riderOpt.isEmpty()) {
            return;
        }

        User rider = riderOpt.get();
        RiderLocation location = riderLocationRepository.findByRider(rider)
                .orElseGet(() -> {
                    RiderLocation newLoc = new RiderLocation();
                    newLoc.setRider(rider);
                    return newLoc;
                });

        location.setOnline(true);
        location.setLastUpdated(LocalDateTime.now());

        // Set location if provided
        if (latitude != null && longitude != null) {
            location.setLatitude(latitude);
            location.setLongitude(longitude);

            // Immediately broadcast to hospital radar
            RiderLocationDto dto = new RiderLocationDto();
            dto.setRiderId(String.valueOf(riderId));
            dto.setRiderName(rider.getName());
            dto.setRiderMobile(rider.getMobileNumber());
            dto.setRiderAadhar(rider.getAadharNo());
            dto.setLatitude(latitude);
            dto.setLongitude(longitude);
            dto.setBusy(location.isBusy()); // Include busy status

            messagingTemplate.convertAndSend("/topic/nearby-riders", dto);
            messagingTemplate.convertAndSend("/topic/global-riders", dto);
        }

        riderLocationRepository.save(location);
    }

    // Overloaded method for backward compatibility
    @Transactional
    public void markRiderOnline(Long riderId) {
        markRiderOnline(riderId, null, null);
    }

    @Transactional
    public void markRiderOffline(Long riderId) {
        Optional<RiderLocation> locationOpt = riderLocationRepository.findByRiderId(riderId);
        locationOpt.ifPresent(location -> {
            location.setOnline(false);
            location.setLastUpdated(LocalDateTime.now());
            riderLocationRepository.save(location);
        });
    }

    @Transactional
    public void assignOrderToRider(Long riderId, Long orderId) {
        Optional<RiderLocation> locationOpt = riderLocationRepository.findByRiderId(riderId);
        Optional<OrderRequest> orderOpt = orderRequestRepository.findById(orderId);

        if (locationOpt.isPresent() && orderOpt.isPresent()) {
            RiderLocation location = locationOpt.get();
            location.setCurrentOrder(orderOpt.get());
            location.setBusy(true);
            riderLocationRepository.save(location);
        }
    }

    @Transactional
    public void releaseRider(Long riderId) {
        Optional<RiderLocation> locationOpt = riderLocationRepository.findByRiderId(riderId);
        locationOpt.ifPresent(location -> {
            location.setCurrentOrder(null);
            location.setBusy(false);
            riderLocationRepository.save(location);
        });
    }

    public List<RiderLocationDto> getRidersNearby(Double facilityLat, Double facilityLng, Double radiusKm) {
        List<RiderLocation> availableRiders = riderLocationRepository.findAvailableRiders();
        List<RiderLocationDto> nearbyRiders = new ArrayList<>();

        for (RiderLocation rl : availableRiders) {
            if (rl.getLatitude() == null || rl.getLongitude() == null) {
                continue;
            }

            double distance = calculateHaversineDistance(
                    facilityLat, facilityLng,
                    rl.getLatitude(), rl.getLongitude()
            );

            if (distance <= radiusKm) {
                RiderLocationDto dto = new RiderLocationDto();
                dto.setRiderId(String.valueOf(rl.getRider().getId()));
                dto.setRiderName(rl.getRider().getName());
                dto.setRiderMobile(rl.getRider().getMobileNumber());
                dto.setRiderAadhar(rl.getRider().getAadharNo());
                dto.setLatitude(rl.getLatitude());
                dto.setLongitude(rl.getLongitude());
                dto.setDistanceKm(Math.round(distance * 100.0) / 100.0);
                dto.setBusy(rl.isBusy()); // Include busy status in DTO
                nearbyRiders.add(dto);
            }
        }

        // Sort by distance (closest first)
        nearbyRiders.sort(Comparator.comparingDouble(RiderLocationDto::getDistanceKm));
        return nearbyRiders;
    }

    public List<RiderLocation> getAvailableRiders() {
        return riderLocationRepository.findAvailableRiders();
    }

    /**
     * Get all available riders with their location info (for facilities without coordinates).
     * Returns all online, non-busy riders regardless of location.
     */
    public List<RiderLocationDto> getAllAvailableRiders() {
        List<RiderLocation> availableRiders = riderLocationRepository.findAvailableRiders();
        List<RiderLocationDto> riderDtos = new ArrayList<>();

        for (RiderLocation rl : availableRiders) {
            RiderLocationDto dto = new RiderLocationDto();
            dto.setRiderId(String.valueOf(rl.getRider().getId()));
            dto.setRiderName(rl.getRider().getName());
            dto.setRiderMobile(rl.getRider().getMobileNumber());
            dto.setRiderAadhar(rl.getRider().getAadharNo());
            dto.setLatitude(rl.getLatitude());
            dto.setLongitude(rl.getLongitude());
            dto.setDistanceKm(null); // No distance calculation without facility coordinates
            dto.setBusy(rl.isBusy());
            riderDtos.add(dto);
        }

        return riderDtos;
    }

    public Optional<RiderLocation> getRiderLocation(Long riderId) {
        return riderLocationRepository.findByRiderId(riderId);
    }

    /**
     * Check if a rider is currently online.
     * Returns false if rider has no location record or is offline.
     */
    public boolean isRiderOnline(Long riderId) {
        Optional<RiderLocation> locationOpt = riderLocationRepository.findByRiderId(riderId);
        return locationOpt.map(RiderLocation::isOnline).orElse(false);
    }

    private double calculateHaversineDistance(double lat1, double lon1, double lat2, double lon2) {
        final int R = 6371; // Earth radius in kilometers

        double latDistance = Math.toRadians(lat2 - lat1);
        double lonDistance = Math.toRadians(lon2 - lon1);

        double a = Math.sin(latDistance / 2) * Math.sin(latDistance / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(lonDistance / 2) * Math.sin(lonDistance / 2);

        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return R * c;
    }
}
