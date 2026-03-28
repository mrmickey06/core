package com.pulsegrid.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.pulsegrid.entity.Inventory;
import com.pulsegrid.entity.User;

@Repository
public interface InventoryRepository extends JpaRepository<Inventory, Long> {
    
    // Find all stock for a specific hospital/pharmacy
    List<Inventory> findByFacility(User facility);
    
    // Find all facilities that have a specific medicine with quantity > 0
    List<Inventory> findByItemNameContainingIgnoreCaseAndQuantityGreaterThan(String itemName, Integer quantity);
}