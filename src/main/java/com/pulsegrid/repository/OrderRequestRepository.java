package com.pulsegrid.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.pulsegrid.entity.OrderRequest;
import com.pulsegrid.entity.User;

@Repository
public interface OrderRequestRepository extends JpaRepository<OrderRequest, Long> {
    
    @Query("SELECT o FROM OrderRequest o " +
           "LEFT JOIN FETCH o.patient " +
           "LEFT JOIN FETCH o.facility " +
           "LEFT JOIN FETCH o.rider " +
           "WHERE o.patient = :patient " +
           "ORDER BY o.orderTime DESC")
    List<OrderRequest> findByPatientOrderByOrderTimeDesc(@Param("patient") User patient);

    @Query("SELECT o FROM OrderRequest o " +
           "LEFT JOIN FETCH o.patient " +
           "LEFT JOIN FETCH o.facility " +
           "LEFT JOIN FETCH o.rider " +
           "WHERE o.facility = :facility " +
           "ORDER BY o.orderTime DESC")
    List<OrderRequest> findByFacilityOrderByOrderTimeDesc(@Param("facility") User facility);

    @Query("SELECT o FROM OrderRequest o " +
           "LEFT JOIN FETCH o.patient " +
           "LEFT JOIN FETCH o.facility " +
           "LEFT JOIN FETCH o.rider " +
           "WHERE o.rider = :rider " +
           "ORDER BY o.orderTime DESC")
    List<OrderRequest> findByRiderOrderByOrderTimeDesc(@Param("rider") User rider);
    @Query("SELECT o FROM OrderRequest o " +
           "LEFT JOIN FETCH o.patient " +
           "LEFT JOIN FETCH o.facility " +
           "LEFT JOIN FETCH o.rider " +
           "WHERE o.isUrgent = true AND o.facility IS NULL " +
           "ORDER BY o.orderTime ASC")
    List<OrderRequest> findByIsUrgentTrueAndFacilityIsNullOrderByOrderTimeAsc();

    @Query("SELECT o FROM OrderRequest o " +
           "LEFT JOIN FETCH o.patient " +
           "LEFT JOIN FETCH o.facility " +
           "LEFT JOIN FETCH o.rider " +
           "WHERE o.facility = :facility AND o.status = :status " +
           "ORDER BY o.orderTime DESC")
    List<OrderRequest> findByFacilityAndStatusOrderByOrderTimeDesc(@Param("facility") User facility, @Param("status") String status);

    // Find orders that hospitals have marked as packed and ready for ANY rider to grab
    @Query("SELECT o FROM OrderRequest o " +
           "LEFT JOIN FETCH o.patient " +
           "LEFT JOIN FETCH o.facility " +
           "LEFT JOIN FETCH o.rider " +
           "WHERE o.status = :status " +
           "ORDER BY o.orderTime ASC")
    List<OrderRequest> findByStatusOrderByOrderTimeAsc(@Param("status") String status);

    // Calculate Today's Earnings for a specific Rider
    @Query("SELECT COALESCE(SUM(o.deliveryFee), 0) FROM OrderRequest o WHERE o.rider = :rider AND o.status = 'DELIVERED' AND DATE(o.orderTime) = CURRENT_DATE")
    Double getTodayEarnings(@Param("rider") User rider);

    // Count Today's Completed Deliveries for a specific Rider
    @Query("SELECT COUNT(o) FROM OrderRequest o WHERE o.rider = :rider AND o.status = 'DELIVERED' AND DATE(o.orderTime) = CURRENT_DATE")
    Integer getTodayOrderCount(@Param("rider") User rider);
}