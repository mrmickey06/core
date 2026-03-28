package com.pulsegrid.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Service;

import com.pulsegrid.dto.SearchResultDto;
import com.pulsegrid.entity.Inventory;
import com.pulsegrid.entity.User;
import com.pulsegrid.repository.InventoryRepository;

@Service
public class InventorySearchService {

    private final InventoryRepository inventoryRepository;

    private static final double MAX_FACILITY_DISTANCE_KM = 50.0;
    private static final double MAX_DROPOFF_DISTANCE_KM = 1.0;

    public InventorySearchService(InventoryRepository inventoryRepository) {
        this.inventoryRepository = inventoryRepository;
    }

    public List<SearchResultDto> findNearbyMedicines(String medicineName, User patient, double maxRadiusKm) {
        // 1. Find all stock in MySQL where quantity > 0
        List<Inventory> allStock = inventoryRepository.findByItemNameContainingIgnoreCaseAndQuantityGreaterThan(medicineName, 0);
        List<SearchResultDto> nearbyResults = new ArrayList<>();

        // Use current location if available, fallback to static location
        Double userLat = patient.getCurrentLatitude() != null ? patient.getCurrentLatitude() : patient.getLatitude();
        Double userLng = patient.getCurrentLongitude() != null ? patient.getCurrentLongitude() : patient.getLongitude();

        if (patient == null || userLat == null || userLng == null) {
            // No location info, return empty list
            return nearbyResults;
        }

        // 2. Loop through results and calculate distance
        for (Inventory stock : allStock) {
            User facility = stock.getFacility();
            if (facility == null || facility.getLatitude() == null || facility.getLongitude() == null) {
                continue;
            }

            double distance = calculateHaversineDistance(
                    userLat, userLng,
                    facility.getLatitude(), facility.getLongitude()
            );

            // 3. Filter by 50km max radius (enforced limit)
            double effectiveRadius = Math.min(maxRadiusKm, MAX_FACILITY_DISTANCE_KM);
            if (distance <= effectiveRadius) {
                SearchResultDto dto = new SearchResultDto();
                dto.setFacilityId(facility.getId());
                dto.setFacilityName(facility.getFacilityName());
                dto.setFacilityLat(facility.getLatitude());
                dto.setFacilityLng(facility.getLongitude());
                dto.setAddress(facility.getLicenseNumber()); // Placeholder for address
                dto.setItemName(stock.getItemName());
                dto.setPrice(stock.getPrice());
                dto.setAvailableQuantity(stock.getQuantity());
                // Round to 2 decimal places
                dto.setDistanceKm(Math.round(distance * 100.0) / 100.0);
                nearbyResults.add(dto);
            }
        }

        // 4. Sort results by closest distance first
        nearbyResults.sort(Comparator.comparingDouble(SearchResultDto::getDistanceKm));
        return nearbyResults;
    }

    // Validate drop-off location is within 1km of user's current location
    public boolean isDropOffValid(Double userLat, Double userLng, Double dropLat, Double dropLng) {
        if (userLat == null || userLng == null || dropLat == null || dropLng == null) {
            return false;
        }
        double distance = calculateHaversineDistance(userLat, userLng, dropLat, dropLng);
        return distance <= MAX_DROPOFF_DISTANCE_KM;
    }

    // Get distance between two points
    public double getDistance(Double lat1, Double lng1, Double lat2, Double lng2) {
        if (lat1 == null || lng1 == null || lat2 == null || lng2 == null) {
            return Double.MAX_VALUE;
        }
        return calculateHaversineDistance(lat1, lng1, lat2, lng2);
    }

    // Mathematical implementation of the Haversine Formula
    public double calculateHaversineDistance(double lat1, double lon1, double lat2, double lon2) {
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