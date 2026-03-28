package com.pulsegrid.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import com.pulsegrid.entity.RiderLocation;
import com.pulsegrid.entity.User;

@Repository
public interface RiderLocationRepository extends JpaRepository<RiderLocation, Long> {

    Optional<RiderLocation> findByRider(User rider);

    Optional<RiderLocation> findByRiderId(Long riderId);

    List<RiderLocation> findByIsOnlineTrue();

    List<RiderLocation> findByIsOnlineTrueAndIsBusyFalse();

    @Query("SELECT rl FROM RiderLocation rl WHERE rl.isOnline = true AND rl.isBusy = false")
    List<RiderLocation> findAvailableRiders();

    @Query("SELECT rl FROM RiderLocation rl WHERE rl.currentOrder.id = :orderId")
    Optional<RiderLocation> findByCurrentOrderId(Long orderId);
}
