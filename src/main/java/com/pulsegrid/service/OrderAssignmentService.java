package com.pulsegrid.service;

import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.pulsegrid.dto.OrderAssignmentDto;
import com.pulsegrid.dto.OrderTrackingDto;
import com.pulsegrid.entity.OrderRequest;
import com.pulsegrid.entity.RiderLocation;
import com.pulsegrid.entity.User;
import com.pulsegrid.repository.OrderRequestRepository;
import com.pulsegrid.repository.UserRepository;

@Service
public class OrderAssignmentService {

    private final OrderRequestRepository orderRepository;
    private final UserRepository userRepository;
    private final RiderLocationService riderLocationService;
    private final SimpMessagingTemplate messagingTemplate;

    // Track which orders have been sent to which riders (for cancellation)
    private final Map<Long, Set<Long>> orderPendingRiders = new ConcurrentHashMap<>();

    public OrderAssignmentService(
            OrderRequestRepository orderRepository,
            UserRepository userRepository,
            RiderLocationService riderLocationService,
            SimpMessagingTemplate messagingTemplate) {
        this.orderRepository = orderRepository;
        this.userRepository = userRepository;
        this.riderLocationService = riderLocationService;
        this.messagingTemplate = messagingTemplate;
    }

    // Send order request to a specific rider via WebSocket
    @Transactional
    public void sendOrderRequestToRider(Long orderId, Long riderId) {
        Optional<OrderRequest> orderOpt = orderRepository.findById(orderId);
        Optional<User> riderOpt = userRepository.findById(riderId);

        if (orderOpt.isEmpty() || riderOpt.isEmpty()) {
            return;
        }

        OrderRequest order = orderOpt.get();
        // rider is validated via riderOpt.isEmpty() check above
        User facility = order.getFacility();

        // Build the assignment DTO
        OrderAssignmentDto dto = new OrderAssignmentDto();
        dto.setOrderId(orderId);
        dto.setRiderId(riderId);
        dto.setFacilityId(facility != null ? facility.getId() : null);
        dto.setFacilityName(facility != null ? facility.getFacilityName() : "Unknown");
        dto.setPickupAddress(facility != null ? facility.getLicenseNumber() : ""); // Using license as address placeholder
        dto.setPickupLat(facility != null ? facility.getLatitude() : null);
        dto.setPickupLng(facility != null ? facility.getLongitude() : null);
        dto.setDropLat(order.getDropOffLatitude());
        dto.setDropLng(order.getDropOffLongitude());
        dto.setItemName(order.getRequestedItem());
        dto.setQuantity(order.getQuantity());
        dto.setDeliveryFee(order.getDeliveryFee());
        dto.setReceiverName(order.getReceiverName());
        dto.setReceiverPhone(order.getReceiverPhone());
        dto.setStatus("PENDING_RIDER_ACCEPTANCE");

        // Update order status
        order.setStatus("PENDING_RIDER_ACCEPTANCE");
        orderRepository.save(order);

        // Track that this order was sent to this rider
        orderPendingRiders.computeIfAbsent(orderId, k -> ConcurrentHashMap.newKeySet()).add(riderId);

        // Send to rider-specific topic
        messagingTemplate.convertAndSend("/topic/rider/" + riderId + "/orders", dto);
    }

    // Rider accepts the order (first-come-first-served)
    @Transactional
    public synchronized boolean acceptOrder(Long orderId, Long riderId) {
        Optional<OrderRequest> orderOpt = orderRepository.findById(orderId);
        Optional<User> riderOpt = userRepository.findById(riderId);

        if (orderOpt.isEmpty() || riderOpt.isEmpty()) {
            return false;
        }

        // Check if rider is online - must be online to accept orders
        if (!riderLocationService.isRiderOnline(riderId)) {
            return false;
        }

        OrderRequest order = orderOpt.get();
        User rider = riderOpt.get();

        // Check if order is still available (first-come-first-served)
        if (order.getRider() != null ||
            (!order.getStatus().equals("PENDING_RIDER_ACCEPTANCE") &&
             !order.getStatus().equals("READY_FOR_PICKUP"))) {
            // Order already taken by another rider
            notifyOrderTaken(orderId, riderId);
            return false;
        }

        // Assign the rider
        order.setRider(rider);
        order.setStatus("RIDER_ASSIGNED");

        // Generate delivery OTP
        String generatedCode = String.format("%04d", new Random().nextInt(10000));
        order.setDeliveryCode(generatedCode);

        orderRepository.save(order);

        // Mark rider as busy
        riderLocationService.assignOrderToRider(riderId, orderId);

        // Broadcast updated rider status to remove from hospital maps
        broadcastRiderStatusUpdate(riderId);

        // Remove from pending riders and notify other riders that order is taken
        Set<Long> pendingRiders = orderPendingRiders.remove(orderId);
        if (pendingRiders != null) {
            for (Long otherRiderId : pendingRiders) {
                if (!otherRiderId.equals(riderId)) {
                    notifyOrderTaken(orderId, otherRiderId);
                }
            }
        }

        // Notify facility that order was accepted
        if (order.getFacility() != null) {
            OrderTrackingDto trackingDto = buildTrackingDto(order, rider);
            messagingTemplate.convertAndSend("/topic/order/" + orderId + "/status", trackingDto);
        }

        return true;
    }

    // Rider rejects the order
    @Transactional
    public void rejectOrder(Long orderId, Long riderId) {
        Set<Long> pendingRiders = orderPendingRiders.get(orderId);
        if (pendingRiders != null) {
            pendingRiders.remove(riderId);
        }
    }

    // Rider picks up the order
    @Transactional
    public void markPickedUp(Long orderId, Long riderId) {
        Optional<OrderRequest> orderOpt = orderRepository.findById(orderId);
        Optional<User> riderOpt = userRepository.findById(riderId);

        if (orderOpt.isEmpty() || riderOpt.isEmpty()) {
            return;
        }

        OrderRequest order = orderOpt.get();
        User rider = riderOpt.get();

        // Verify this rider is assigned
        if (order.getRider() == null || !order.getRider().getId().equals(riderId)) {
            return;
        }

        order.setStatus("IN_TRANSIT");
        orderRepository.save(order);

        // Notify user that order is picked up
        OrderTrackingDto trackingDto = buildTrackingDto(order, rider);
        messagingTemplate.convertAndSend("/topic/order/" + orderId + "/status", trackingDto);
    }

    // Complete delivery
    @Transactional
    public boolean completeDelivery(Long orderId, Long riderId, String otpCode) {
        Optional<OrderRequest> orderOpt = orderRepository.findById(orderId);

        if (orderOpt.isEmpty()) {
            return false;
        }

        OrderRequest order = orderOpt.get();

        // Verify this rider is assigned
        if (order.getRider() == null || !order.getRider().getId().equals(riderId)) {
            return false;
        }

        // Verify OTP
        if (order.getDeliveryCode() == null || !order.getDeliveryCode().equals(otpCode)) {
            return false;
        }

        order.setStatus("DELIVERED");
        order.setDeliveryCode(null);
        orderRepository.save(order);

        // Release rider
        riderLocationService.releaseRider(riderId);

        // Broadcast updated rider status to show as available on hospital maps
        broadcastRiderStatusUpdate(riderId);

        // Notify user
        OrderTrackingDto trackingDto = buildTrackingDto(order, order.getRider());
        messagingTemplate.convertAndSend("/topic/order/" + orderId + "/status", trackingDto);

        return true;
    }

    // Rider cancels/rejects order after accepting or during transit
    @Transactional
    public boolean cancelOrderByRider(Long orderId, Long riderId, String reason) {
        Optional<OrderRequest> orderOpt = orderRepository.findById(orderId);

        if (orderOpt.isEmpty()) {
            return false;
        }

        OrderRequest order = orderOpt.get();

        // Verify this rider is assigned
        if (order.getRider() == null || !order.getRider().getId().equals(riderId)) {
            return false;
        }

        // Only allow cancellation for RIDER_ASSIGNED or IN_TRANSIT status
        String status = order.getStatus();
        if (!status.equals("RIDER_ASSIGNED") && !status.equals("IN_TRANSIT")) {
            return false;
        }

        // Reset the order to READY_FOR_PICKUP so hospital can assign a new rider
        order.setRider(null);
        order.setStatus("READY_FOR_PICKUP");
        order.setDeliveryCode(null); // Clear OTP

        orderRepository.save(order);

        // Release the rider
        riderLocationService.releaseRider(riderId);

        // Broadcast rider status to show as available again
        broadcastRiderStatusUpdate(riderId);

        // Notify facility and user about cancellation
        OrderTrackingDto trackingDto = buildTrackingDto(order, null);
        messagingTemplate.convertAndSend("/topic/order/" + orderId + "/status", trackingDto);

        return true;
    }

    // Notify rider that order was taken by someone else
    private void notifyOrderTaken(Long orderId, Long riderId) {
        OrderAssignmentDto dto = new OrderAssignmentDto();
        dto.setOrderId(orderId);
        dto.setStatus("ORDER_TAKEN");
        messagingTemplate.convertAndSend("/topic/rider/" + riderId + "/orders", dto);
    }

    // Build tracking DTO for WebSocket updates
    public OrderTrackingDto buildTrackingDto(OrderRequest order, User rider) {
        OrderTrackingDto dto = new OrderTrackingDto();
        dto.setOrderId(order.getId());
        dto.setStatus(order.getStatus());
        dto.setPickupLat(order.getFacility() != null ? order.getFacility().getLatitude() : null);
        dto.setPickupLng(order.getFacility() != null ? order.getFacility().getLongitude() : null);
        dto.setDropLat(order.getDropOffLatitude());
        dto.setDropLng(order.getDropOffLongitude());
        dto.setItemName(order.getRequestedItem());
        dto.setFacilityName(order.getFacility() != null ? order.getFacility().getFacilityName() : "Unknown");
        dto.setDeliveryCode(order.getDeliveryCode()); // Include OTP for user display
        dto.setReceiverName(order.getReceiverName());
        dto.setReceiverPhone(order.getReceiverPhone());

        if (rider != null) {
            dto.setRiderId(String.valueOf(rider.getId()));
            dto.setRiderName(rider.getName());
            dto.setRiderPhone(rider.getMobileNumber());

            // Get rider's current location
            Optional<RiderLocation> riderLocationOpt = riderLocationService.getRiderLocation(rider.getId());
            if (riderLocationOpt.isPresent()) {
                RiderLocation rl = riderLocationOpt.get();
                dto.setRiderLat(rl.getLatitude());
                dto.setRiderLng(rl.getLongitude());
            }
        }

        return dto;
    }

    // Get order tracking info
    public OrderTrackingDto getOrderTracking(Long orderId) {
        Optional<OrderRequest> orderOpt = orderRepository.findById(orderId);
        if (orderOpt.isEmpty()) {
            return null;
        }

        OrderRequest order = orderOpt.get();
        return buildTrackingDto(order, order.getRider());
    }

    // Broadcast rider status update to facilities
    private void broadcastRiderStatusUpdate(Long riderId) {
        Optional<com.pulsegrid.entity.RiderLocation> riderLocationOpt = riderLocationService.getRiderLocation(riderId);
        if (riderLocationOpt.isPresent()) {
            com.pulsegrid.entity.RiderLocation location = riderLocationOpt.get();

            // Create DTO with current status
            com.pulsegrid.dto.RiderLocationDto dto = new com.pulsegrid.dto.RiderLocationDto();
            dto.setRiderId(String.valueOf(riderId));
            dto.setRiderName(location.getRider().getName());
            dto.setRiderMobile(location.getRider().getMobileNumber());
            dto.setRiderAadhar(location.getRider().getAadharNo());
            dto.setLatitude(location.getLatitude());
            dto.setLongitude(location.getLongitude());
            dto.setBusy(location.isBusy()); // This will be true after assignment

            // Broadcast to facilities
            messagingTemplate.convertAndSend("/topic/nearby-riders", dto);
            messagingTemplate.convertAndSend("/topic/global-riders", dto);
        }
    }
}
