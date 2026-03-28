package com.pulsegrid.service;

import java.util.List;
import java.util.Random;

import org.springframework.stereotype.Service;

import com.pulsegrid.entity.Inventory;
import com.pulsegrid.entity.OrderRequest;
import com.pulsegrid.entity.User;
import com.pulsegrid.repository.InventoryRepository;
import com.pulsegrid.repository.OrderRequestRepository;

import jakarta.transaction.Transactional;

@Service
public class OrderWorkflowService {

    private final OrderRequestRepository orderRepository;
    private final InventoryRepository inventoryRepository;
    private final RiderLocationService riderLocationService;

    public OrderWorkflowService(OrderRequestRepository orderRepository, InventoryRepository inventoryRepository,
                               RiderLocationService riderLocationService) {
        this.orderRepository = orderRepository;
        this.inventoryRepository = inventoryRepository;
        this.riderLocationService = riderLocationService;
    }

    @Transactional
    public boolean claimUrgentOrder(Long orderId, User claimingFacility) {
        OrderRequest order = orderRepository.findById(orderId).orElseThrow();
        if (order.getFacility() != null) return false; 
        
        order.setFacility(claimingFacility);
        order.setStatus("ACCEPTED_BY_FACILITY");
        orderRepository.save(order);
        return true;
    }

    // Assigns rider, deducts stock, AND generates the secret Delivery Code!
    @Transactional
    public void assignRiderAndDeductStock(Long orderId, User rider) {
        OrderRequest order = orderRepository.findById(orderId).orElseThrow();

        order.setRider(rider);
        order.setStatus("RIDER_ASSIGNED"); // Changed: Set to RIDER_ASSIGNED, not IN_TRANSIT

        // Generate a random 4-digit OTP (e.g., "4921")
        String generatedCode = String.format("%04d", new Random().nextInt(10000));
        order.setDeliveryCode(generatedCode);

        orderRepository.save(order);

        // Deduct inventory
        List<Inventory> stocks = inventoryRepository.findByFacility(order.getFacility());
        for (Inventory stock : stocks) {
            if (stock.getItemName().equalsIgnoreCase(order.getRequestedItem())) {
                stock.setQuantity(Math.max(stock.getQuantity() - order.getQuantity(), 0));
                inventoryRepository.save(stock);
                break;
            }
        }
    }

    public void assignRiderToOrder(Long orderId, String riderId) {
        // This is a conceptual method. You would need to implement the logic to find the User by riderId
        // and then call the existing assignRiderAndDeductStock method.
        // For example:
        // User rider = userRepository.findByMobileNumber(riderId).orElseThrow(() -> new RuntimeException("Rider not found!"));
        // assignRiderAndDeductStock(orderId, rider);
    }

    // The Rider enters the code to complete the delivery
    @Transactional
    public boolean verifyDeliveryCodeAndComplete(Long orderId, String inputCode) {
        OrderRequest order = orderRepository.findById(orderId).orElseThrow();
        
        // Check if the code matches
        if (order.getDeliveryCode() != null && order.getDeliveryCode().equals(inputCode)) {
            order.setStatus("DELIVERED");
            order.setDeliveryCode(null); // Remove code from dashboard for security
            orderRepository.save(order);
            return true;
        }
        return false; // Wrong code!
    }
    // --- ADD THESE TO YOUR EXISTING OrderWorkflowService.java ---

    // 1. Hospital clicks "Mark as Packed & Request Rider"
    @Transactional
    public void markReadyForPickup(Long orderId) {
        OrderRequest order = orderRepository.findById(orderId).orElseThrow();
        order.setStatus("READY_FOR_PICKUP");
        
        // Base delivery fee + extra if it's an urgent blood run
        double baseFee = 50.0;
        if (order.isUrgent()) {
            baseFee += 100.0; // Premium pay for riders on urgent runs!
        }
        order.setDeliveryFee(baseFee);
        
        orderRepository.save(order);
    }

    @Transactional
    public void markAsPickedUp(Long orderId) {
        OrderRequest order = orderRepository.findById(orderId).orElseThrow();
        order.setStatus("IN_TRANSIT");
        orderRepository.save(order);
    }

    // 2. Rider clicks "Accept Delivery" on their Zomato-style dashboard
    @Transactional
    public boolean riderAcceptsDelivery(Long orderId, User rider) {
        OrderRequest order = orderRepository.findById(orderId).orElseThrow();

        // Check if rider is online - must be online to accept orders
        if (!riderLocationService.isRiderOnline(rider.getId())) {
            return false;
        }

        // Prevent race condition: if another rider already clicked accept, reject this one
        if (order.getRider() != null || !order.getStatus().equals("READY_FOR_PICKUP")) {
            return false;
        }

        order.setRider(rider);
        order.setStatus("IN_TRANSIT");
        
        // Generate the 4-digit OTP for the patient handoff
        String generatedCode = String.format("%04d", new java.util.Random().nextInt(10000));
        order.setDeliveryCode(generatedCode);
        
        orderRepository.save(order);

        // Deduct inventory when the rider officially takes it
        List<Inventory> stocks = inventoryRepository.findByFacility(order.getFacility());
        for (Inventory stock : stocks) {
            if (stock.getItemName().equalsIgnoreCase(order.getRequestedItem())) {
                stock.setQuantity(Math.max(stock.getQuantity() - order.getQuantity(), 0));
                inventoryRepository.save(stock);
                break;
            }
        }
        return true;
    }
}