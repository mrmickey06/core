


package com.pulsegrid.controller;

import com.pulsegrid.dto.OrderTrackingDto;
import com.pulsegrid.dto.SearchResultDto;
import com.pulsegrid.entity.OrderRequest;
import com.pulsegrid.entity.User;
import com.pulsegrid.repository.OrderRequestRepository;
import com.pulsegrid.repository.UserRepository;
import com.pulsegrid.service.AiIntegrationService;
import com.pulsegrid.service.InventorySearchService;
import com.pulsegrid.service.OrderAssignmentService;
import com.pulsegrid.security.CustomUserDetails;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.time.LocalDateTime;
import java.util.*;
import java.util.regex.*;

@Controller
@RequestMapping("/user")
public class UserDashboardController {

    private static final Logger log = LoggerFactory.getLogger(UserDashboardController.class);

    private final InventorySearchService searchService;
    private final AiIntegrationService aiService;
    private final OrderRequestRepository orderRepository;
    private final UserRepository userRepository;
    private final OrderAssignmentService orderAssignmentService;
    private final SimpMessagingTemplate messagingTemplate;

    public UserDashboardController(InventorySearchService searchService, AiIntegrationService aiService,
                                   OrderRequestRepository orderRepository, UserRepository userRepository,
                                   OrderAssignmentService orderAssignmentService,
                                   SimpMessagingTemplate messagingTemplate) {
        this.searchService = searchService;
        this.aiService = aiService;
        this.orderRepository = orderRepository;
        this.userRepository = userRepository;
        this.orderAssignmentService = orderAssignmentService;
        this.messagingTemplate = messagingTemplate;
    }

    @GetMapping("/dashboard")
    public String viewDashboard(@AuthenticationPrincipal CustomUserDetails userDetails, Model model) {
        return viewDashboardInternal(userDetails, model);
    }

    // Internal method to allow direct calls with CustomUserDetails
    private String viewDashboardInternal(CustomUserDetails userDetails, Model model) {
        User patient = userDetails.getUser();
        List<OrderRequest> orders = orderRepository.findByPatientOrderByOrderTimeDesc(patient);

        // Convert entities to DTOs for safe JavaScript serialization
        List<OrderTrackingDto> orderDtos = orders.stream()
                .map(this::convertToOrderDto)
                .toList();

        model.addAttribute("patient", patient);
        model.addAttribute("myOrders", orders); // Keep original for template display
        model.addAttribute("myOrdersForJs", orderDtos); // Safe DTOs for JavaScript
        return "user/user_dashboard";
    }

    // Cancel an order (user-initiated)
    @PostMapping("/order/cancel/{orderId}")
    public String cancelOrder(@PathVariable Long orderId, @AuthenticationPrincipal CustomUserDetails userDetails) {
        OrderRequest order = orderRepository.findById(orderId).orElse(null);
        if (order == null || !order.getPatient().getId().equals(userDetails.getUser().getId())) {
            return "redirect:/user/dashboard?error=cancel_failed";
        }
        // Only allow cancel if not already delivered or cancelled
        if (order.getStatus().equals("DELIVERED") || order.getStatus().equals("CANCELLED")) {
            return "redirect:/user/dashboard?error=cancel_not_allowed";
        }
        order.setStatus("CANCELLED");
        orderRepository.save(order);

        // Broadcast cancellation status via WebSocket for real-time UI update
        OrderTrackingDto trackingDto = convertToOrderDto(order);
        messagingTemplate.convertAndSend("/topic/order/" + order.getId() + "/status", trackingDto);

        return "redirect:/user/dashboard?success=order_cancelled";
    }

    // Helper method to convert OrderRequest to OrderTrackingDto for safe JavaScript serialization
    private OrderTrackingDto convertToOrderDto(OrderRequest order) {
        OrderTrackingDto dto = new OrderTrackingDto();
        dto.setOrderId(order.getId());
        dto.setStatus(order.getStatus());
        dto.setItemName(order.getRequestedItem());
        dto.setFacilityName(order.getFacility() != null ? order.getFacility().getFacilityName() : null);
        dto.setRiderName(order.getRider() != null ? order.getRider().getName() : null);
        dto.setRiderPhone(order.getRider() != null ? order.getRider().getMobileNumber() : null);
        dto.setRiderId(order.getRider() != null ? order.getRider().getId().toString() : null);
        dto.setDropLat(order.getDropOffLatitude());
        dto.setDropLng(order.getDropOffLongitude());
        dto.setDeliveryCode(order.getDeliveryCode()); // Include OTP for display
        dto.setReceiverName(order.getReceiverName());
        dto.setReceiverPhone(order.getReceiverPhone());

        // Set pickup location based on facility location if available
        if (order.getFacility() != null) {
            dto.setPickupLat(order.getFacility().getLatitude());
            dto.setPickupLng(order.getFacility().getLongitude());
        }

        return dto;
    }

    // Update user's current location
    @PostMapping("/update-location")
    @ResponseBody
    public Map<String, Object> updateLocation(
            @RequestParam Double latitude,
            @RequestParam Double longitude,
            @AuthenticationPrincipal CustomUserDetails userDetails) {

        Map<String, Object> response = new HashMap<>();
        try {
            User user = userDetails.getUser();
            user.setCurrentLatitude(latitude);
            user.setCurrentLongitude(longitude);
            user.setLocationUpdatedAt(LocalDateTime.now());
            userRepository.save(user);

            response.put("success", true);
            response.put("message", "Location updated successfully");
        } catch (Exception e) {
            response.put("success", false);
            response.put("message", "Failed to update location: " + e.getMessage());
        }
        return response;
    }

    // Validate drop-off location (must be within 1km of user's current location)
    @PostMapping("/validate-dropoff")
    @ResponseBody
    public Map<String, Object> validateDropoff(
            @RequestParam Double userLat,
            @RequestParam Double userLng,
            @RequestParam Double dropLat,
            @RequestParam Double dropLng) {

        Map<String, Object> response = new HashMap<>();
        double distance = searchService.getDistance(userLat, userLng, dropLat, dropLng);

        if (distance > 1.0) {
            response.put("valid", false);
            response.put("distance", Math.round(distance * 100.0) / 100.0);
            response.put("message", "Drop-off location must be within 1km of your current location. Current distance: " +
                         String.format("%.2f", distance) + " km");
        } else {
            response.put("valid", true);
            response.put("distance", Math.round(distance * 100.0) / 100.0);
            response.put("message", "Valid drop-off location");
        }
        return response;
    }

    // Manual Text Search
    @PostMapping("/search")
    public String searchMedicine(@RequestParam String query, @AuthenticationPrincipal CustomUserDetails userDetails, Model model) {
        try {
            User patient = userDetails.getUser();
            log.info("User {} searching for: {}", patient.getName(), query);

            // Use current location if available, fallback to static location
            Double userLat = patient.getCurrentLatitude() != null ? patient.getCurrentLatitude() : patient.getLatitude();
            Double userLng = patient.getCurrentLongitude() != null ? patient.getCurrentLongitude() : patient.getLongitude();

            if (userLat == null || userLng == null) {
                log.warn("User {} location not available", patient.getName());
                model.addAttribute("searchResults", null);
                model.addAttribute("searchQuery", query);
                model.addAttribute("searchError", "Your location is not available. Please enable location access to search for nearby medicines.");
                return viewDashboardInternal(userDetails, model);
            }

            // Always use 50km max radius
            List<SearchResultDto> results = searchService.findNearbyMedicines(query, patient, 50.0);
            log.info("Search returned {} results for user {}", results.size(), patient.getName());

            model.addAttribute("searchResults", results);
            model.addAttribute("searchQuery", query);
        } catch (Exception e) {
            log.error("Search failed for user {} with query '{}'", userDetails.getUser().getName(), query, e);
            model.addAttribute("searchResults", null);
            model.addAttribute("searchQuery", query);
            model.addAttribute("searchError", "An error occurred while searching: " + e.getMessage() + ". Please try again later.");
        }
        return viewDashboardInternal(userDetails, model);
    }

    // AI Prescription Upload
    @PostMapping("/ai-upload")
    public String uploadPrescription(@RequestParam("file") MultipartFile file, @AuthenticationPrincipal CustomUserDetails userDetails, Model model) {
        try {
            List<String> medicines = aiService.extractMedicinesFromImage(file);
            if (!medicines.isEmpty()) {
                // For hackathon, just search the first detected medicine automatically
                return searchMedicine(medicines.get(0), userDetails, model);
            }
        } catch (Exception e) {
            model.addAttribute("aiError", "Failed to read prescription.");
        }
        return viewDashboardInternal(userDetails, model);
    }

    // Place the Order (legacy single item)
    @PostMapping("/order/place")
    public String placeOrder(@RequestParam String facilityName, @RequestParam String itemName,
                             @RequestParam Double price, @RequestParam(required = false) boolean isUrgent,
                             @RequestParam(required = false) Double dropOffLatitude, @RequestParam(required = false) Double dropOffLongitude,
                             @AuthenticationPrincipal CustomUserDetails userDetails) {

        OrderRequest order = new OrderRequest();
        order.setPatient(userDetails.getUser());
        order.setRequestedItem(itemName);
        order.setQuantity(1); // Default to 1 for hackathon speed
        order.setUrgent(isUrgent);
        order.setTotalCost(price + (isUrgent ? 100.0 : 0.0)); // Add premium if urgent
        order.setDropOffLatitude(dropOffLatitude);
        order.setDropOffLongitude(dropOffLongitude);

        if (isUrgent) {
            // Broadcast mode! Don't assign a facility yet.
            order.setFacility(null);
            order.setStatus("BROADCASTING");
        } else {
            // Standard order: Assign directly to the chosen hospital/pharmacy
            User facility = userRepository.findByFacilityName(facilityName).get(0); // Quick fetch
            order.setFacility(facility);
            order.setStatus("ACCEPTED_BY_FACILITY");
        }

        orderRepository.save(order);
        return "redirect:/user/dashboard?success=order_placed";
    }

    @PostMapping("/order/place-cart")
    public String placeCartOrder(@RequestParam String cartData,
                                 @RequestParam String receiverName,
                                 @RequestParam String receiverPhone,
                                 @RequestParam(required = false) boolean isUrgent,
                                 @RequestParam(required = false) Double dropOffLatitude,
                                 @RequestParam(required = false) Double dropOffLongitude,
                                 @AuthenticationPrincipal CustomUserDetails userDetails,
                                 Model model) {

        try {
            // Validate required fields
            if (cartData == null || cartData.trim().isEmpty()) {
                log.error("Cart data is empty for user {}", userDetails.getUser().getName());
                model.addAttribute("searchError", "Cart is empty. Please add items before placing order.");
                return viewDashboardInternal(userDetails, model);
            }

            if (receiverName == null || receiverName.trim().isEmpty()) {
                log.error("Receiver name is empty for user {}", userDetails.getUser().getName());
                model.addAttribute("searchError", "Receiver name is required.");
                return viewDashboardInternal(userDetails, model);
            }

            if (receiverPhone == null || receiverPhone.trim().isEmpty()) {
                log.error("Receiver phone is empty for user {}", userDetails.getUser().getName());
                model.addAttribute("searchError", "Receiver phone number is required.");
                return viewDashboardInternal(userDetails, model);
            }

            if (dropOffLatitude == null || dropOffLongitude == null) {
                log.error("Drop-off location not provided for user {}", userDetails.getUser().getName());
                model.addAttribute("searchError", "Please select a drop-off location on the map.");
                return viewDashboardInternal(userDetails, model);
            }

            // Parse cart data JSON manually (simple regex-based parsing)
            List<CartItem> cartItems = parseCartItems(cartData);

            if (cartItems.isEmpty()) {
                log.error("No valid cart items found for user {}", userDetails.getUser().getName());
                model.addAttribute("searchError", "No valid items found in cart. Please add items before placing order.");
                return viewDashboardInternal(userDetails, model);
            }

            for (CartItem item : cartItems) {
                OrderRequest order = new OrderRequest();
                order.setPatient(userDetails.getUser());
                order.setRequestedItem(item.itemName);
                order.setQuantity(item.quantity);
                order.setUrgent(isUrgent);

                // Calculate cost: item price * quantity + urgent premium if applicable
                double itemCost = item.price * item.quantity;
                order.setTotalCost(itemCost + (isUrgent ? 100.0 : 0.0));

                // Set drop-off location
                order.setDropOffLatitude(dropOffLatitude);
                order.setDropOffLongitude(dropOffLongitude);

                // Set receiver details
                order.setReceiverName(receiverName);
                order.setReceiverPhone(receiverPhone);

                if (isUrgent) {
                    // Broadcast mode! Don't assign a facility yet.
                    order.setFacility(null);
                    order.setStatus("BROADCASTING");
                } else {
                    // Standard order: Assign directly to the chosen facility
                    List<User> facilities = userRepository.findByFacilityName(item.facilityName);
                    if (!facilities.isEmpty()) {
                        order.setFacility(facilities.get(0));
                        order.setStatus("ACCEPTED_BY_FACILITY");
                    } else {
                        order.setStatus("BROADCASTING"); // Fallback to broadcast if facility not found
                    }
                }

                OrderRequest savedOrder = orderRepository.save(order);

                // Broadcast order status via WebSocket for real-time updates
                OrderTrackingDto trackingDto = convertToOrderDto(savedOrder);
                messagingTemplate.convertAndSend("/topic/order/" + savedOrder.getId() + "/status", trackingDto);
            }

            return "redirect:/user/dashboard?success=order_placed";

        } catch (Exception e) {
            log.error("Failed to place cart order for user {}", userDetails.getUser().getName(), e);
            model.addAttribute("searchError", "Failed to place order: " + e.getMessage() + ". Please try again.");
            return viewDashboardInternal(userDetails, model);
        }
    }

    // Simple JSON array parser for cart items
    private List<CartItem> parseCartItems(String json) {
        List<CartItem> items = new ArrayList<>();

        // Pattern to match each cart item object in the JSON array
        Pattern itemPattern = Pattern.compile("\\{[^}]+\\}");
        Matcher itemMatcher = itemPattern.matcher(json);

        while (itemMatcher.find()) {
            String itemJson = itemMatcher.group();
            CartItem item = new CartItem();

            // Extract facilityName
            Pattern facilityPattern = Pattern.compile("\"facilityName\"\\s*:\\s*\"([^\"]+)\"");
            Matcher facilityMatcher = facilityPattern.matcher(itemJson);
            if (facilityMatcher.find()) {
                item.facilityName = facilityMatcher.group(1);
            }

            // Extract itemName
            Pattern namePattern = Pattern.compile("\"itemName\"\\s*:\\s*\"([^\"]+)\"");
            Matcher nameMatcher = namePattern.matcher(itemJson);
            if (nameMatcher.find()) {
                item.itemName = nameMatcher.group(1);
            }

            // Extract price
            Pattern pricePattern = Pattern.compile("\"price\"\\s*:\\s*([\\d.]+)");
            Matcher priceMatcher = pricePattern.matcher(itemJson);
            if (priceMatcher.find()) {
                item.price = Double.valueOf(priceMatcher.group(1));
            }

            // Extract quantity
            Pattern qtyPattern = Pattern.compile("\"quantity\"\\s*:\\s*(\\d+)");
            Matcher qtyMatcher = qtyPattern.matcher(itemJson);
            if (qtyMatcher.find()) {
                item.quantity = Integer.valueOf(qtyMatcher.group(1));
            }

            if (item.itemName != null && item.facilityName != null) {
                items.add(item);
            }
        }

        return items;
    }

    // Get live tracking info for an order
    @GetMapping("/order/track/{orderId}")
    @ResponseBody
    public OrderTrackingDto getOrderTracking(@PathVariable Long orderId) {
        return orderAssignmentService.getOrderTracking(orderId);
    }

    // Inner class for cart item
    private static class CartItem {
        String facilityName;
        String itemName;
        Double price = 0.0;
        Integer quantity = 1;
    }
}