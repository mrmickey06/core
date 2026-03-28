package com.pulsegrid.controller;

import java.util.HashMap;
import java.util.Map;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import com.pulsegrid.dto.OrderTrackingDto;
import com.pulsegrid.entity.Role;
import com.pulsegrid.entity.User;
import com.pulsegrid.repository.OrderRequestRepository;
import com.pulsegrid.security.CustomUserDetails;
import com.pulsegrid.service.OrderAssignmentService;
import com.pulsegrid.service.OrderWorkflowService;
import com.pulsegrid.service.RiderLocationService;

@Controller
@RequestMapping("/rider")
public class RiderDashboardController {

    private final OrderRequestRepository orderRepository;
    private final OrderWorkflowService orderWorkflowService;
    private final RiderLocationService riderLocationService;
    private final OrderAssignmentService orderAssignmentService;

    public RiderDashboardController(
            OrderRequestRepository orderRepository,
            OrderWorkflowService orderWorkflowService,
            RiderLocationService riderLocationService,
            OrderAssignmentService orderAssignmentService) {
        this.orderRepository = orderRepository;
        this.orderWorkflowService = orderWorkflowService;
        this.riderLocationService = riderLocationService;
        this.orderAssignmentService = orderAssignmentService;
    }

    @GetMapping("/dashboard")
    public String viewDashboard(@AuthenticationPrincipal CustomUserDetails userDetails, Model model) {
        if (userDetails == null || userDetails.getUser() == null) {
            return "redirect:/login";
        }

        User rider = userDetails.getUser();
        model.addAttribute("rider", rider);

        // Zomato/Blinkit Stats Box
        Double earnings = orderRepository.getTodayEarnings(rider);
        Integer orderCount = orderRepository.getTodayOrderCount(rider);
        model.addAttribute("todayEarnings", earnings != null ? earnings : 0.0);
        model.addAttribute("todayOrders", orderCount != null ? orderCount : 0);

        // Check if rider is currently online
        model.addAttribute("isRiderOnline", riderLocationService.isRiderOnline(rider.getId()));

        // REMOVED: Don't show ALL "READY_FOR_PICKUP" orders globally to all riders
        // Orders should only come via WebSocket when hospital explicitly selects this rider
        // The "Available Jobs" tab now only shows orders assigned to this specific rider via WebSocket
        // model.addAttribute("availableRequests", orderRepository.findByStatusOrderByOrderTimeAsc("READY_FOR_PICKUP"));

        // The Rider's personal active/past deliveries
        model.addAttribute("myDeliveries", orderRepository.findByRiderOrderByOrderTimeDesc(rider));

        return "rider/rider_dashboard";
    }

    // Mark rider as online (starts location tracking)
    @PostMapping("/go-online")
    @ResponseBody
    public Map<String, Object> goOnline(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @org.springframework.web.bind.annotation.RequestBody(required = false) Map<String, Double> locationData) {
        Map<String, Object> response = new HashMap<>();

        try {
            // Check authentication first
            if (userDetails == null) {
                response.put("success", false);
                response.put("message", "Authentication required. Please login again.");
                response.put("errorCode", "AUTH_REQUIRED");
                return response;
            }

            User user = userDetails.getUser();
            if (user == null) {
                response.put("success", false);
                response.put("message", "User information not found. Please login again.");
                response.put("errorCode", "USER_NOT_FOUND");
                return response;
            }

            // Check if user is banned
            if (user.isBanned()) {
                response.put("success", false);
                response.put("message", "Your account has been suspended. Contact support.");
                response.put("errorCode", "ACCOUNT_BANNED");
                return response;
            }

            // Check if user has RIDER role
            if (user.getRole() != Role.RIDER) {
                response.put("success", false);
                response.put("message", "Access denied. You must be a registered rider.");
                response.put("errorCode", "ROLE_NOT_RIDER");
                response.put("currentRole", user.getRole().toString());
                return response;
            }

            // Extract location data
            Double latitude = null;
            Double longitude = null;

            if (locationData != null) {
                latitude = locationData.get("latitude");
                longitude = locationData.get("longitude");

                // Validate location data if provided
                if (latitude != null && longitude != null) {
                    if (latitude < -90 || latitude > 90 || longitude < -180 || longitude > 180) {
                        response.put("success", false);
                        response.put("message", "Invalid location coordinates provided.");
                        response.put("errorCode", "INVALID_COORDINATES");
                        return response;
                    }
                }
            }

            // Call the service
            riderLocationService.markRiderOnline(user.getId(), latitude, longitude);

            response.put("success", true);
            response.put("message", "You are now online");
            response.put("riderId", user.getId());
            response.put("riderName", user.getName());
            if (latitude != null && longitude != null) {
                response.put("location", Map.of("latitude", latitude, "longitude", longitude));
            }

        } catch (org.springframework.dao.DataAccessException e) {
            response.put("success", false);
            response.put("message", "Database error. Please try again.");
            response.put("errorCode", "DATABASE_ERROR");
            System.err.println("Database error in goOnline: " + e.getMessage());
        } catch (Exception e) {
            response.put("success", false);
            response.put("message", "Failed to go online: " + e.getMessage());
            response.put("errorCode", "GENERAL_ERROR");
            System.err.println("Error in goOnline: " + e.getMessage());
            e.printStackTrace();
        }
        return response;
    }

    // Mark rider as offline
    @PostMapping("/go-offline")
    @ResponseBody
    public Map<String, Object> goOffline(@AuthenticationPrincipal CustomUserDetails userDetails) {
        Map<String, Object> response = new HashMap<>();
        try {
            riderLocationService.markRiderOffline(userDetails.getUser().getId());
            response.put("success", true);
            response.put("message", "You are now offline");
        } catch (Exception e) {
            response.put("success", false);
            response.put("message", "Failed to go offline: " + e.getMessage());
        }
        return response;
    }

    // Accept order via WebSocket notification (priority-based)
    @PostMapping("/order/accept/{orderId}")
    @ResponseBody
    public Map<String, Object> acceptOrderRequest(
            @PathVariable Long orderId,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        Map<String, Object> response = new HashMap<>();
        Long riderId = userDetails.getUser().getId();

        // Check if rider is online first
        if (!riderLocationService.isRiderOnline(riderId)) {
            response.put("success", false);
            response.put("message", "You must be online to accept orders. Please go online first.");
            return response;
        }

        boolean success = orderAssignmentService.acceptOrder(orderId, riderId);
        if (success) {
            response.put("success", true);
            response.put("message", "Order accepted successfully");

            // Get order tracking info for navigation
            OrderTrackingDto tracking = orderAssignmentService.getOrderTracking(orderId);
            response.put("tracking", tracking);
        } else {
            response.put("success", false);
            response.put("message", "Order already taken by another rider");
        }
        return response;
    }

    // Reject order request
    @PostMapping("/order/reject/{orderId}")
    @ResponseBody
    public Map<String, Object> rejectOrderRequest(
            @PathVariable Long orderId,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        Map<String, Object> response = new HashMap<>();
        orderAssignmentService.rejectOrder(orderId, userDetails.getUser().getId());
        response.put("success", true);
        response.put("message", "Order rejected");
        return response;
    }

    // Mark order as picked up
    @PostMapping("/order/pickup/{orderId}")
    @ResponseBody
    public Map<String, Object> markOrderPickedUp(
            @PathVariable Long orderId,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        Map<String, Object> response = new HashMap<>();
        orderAssignmentService.markPickedUp(orderId, userDetails.getUser().getId());
        response.put("success", true);
        response.put("message", "Order marked as picked up");

        // Get updated tracking info
        OrderTrackingDto tracking = orderAssignmentService.getOrderTracking(orderId);
        response.put("tracking", tracking);
        return response;
    }

    // Complete delivery with OTP verification
    @PostMapping("/order/complete/{orderId}")
    @ResponseBody
    public Map<String, Object> completeDelivery(
            @PathVariable Long orderId,
            @RequestParam String otpCode,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        Map<String, Object> response = new HashMap<>();
        boolean success = orderAssignmentService.completeDelivery(
                orderId, userDetails.getUser().getId(), otpCode);
        if (success) {
            response.put("success", true);
            response.put("message", "Delivery completed! Payment earned.");
        } else {
            response.put("success", false);
            response.put("message", "Invalid OTP code");
        }
        return response;
    }

    // Cancel/Reject order after accepting or during transit
    @PostMapping("/order/cancel/{orderId}")
    @ResponseBody
    public Map<String, Object> cancelOrder(
            @PathVariable Long orderId,
            @RequestParam(required = false) String reason,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        Map<String, Object> response = new HashMap<>();
        Long riderId = userDetails.getUser().getId();

        boolean success = orderAssignmentService.cancelOrderByRider(orderId, riderId, reason);
        if (success) {
            response.put("success", true);
            response.put("message", "Order cancelled. The hospital will assign a new rider.");
        } else {
            response.put("success", false);
            response.put("message", "Unable to cancel order. It may have already been delivered.");
        }
        return response;
    }

    // Legacy endpoint - Rider clicks "Accept Job"
    @PostMapping("/delivery/accept/{orderId}")
    public String acceptDeliveryJob(@PathVariable Long orderId, @AuthenticationPrincipal CustomUserDetails userDetails) {
        // Check if rider is online first
        if (!riderLocationService.isRiderOnline(userDetails.getUser().getId())) {
            return "redirect:/rider/dashboard?error=must_be_online_to_accept_orders";
        }

        boolean success = orderWorkflowService.riderAcceptsDelivery(orderId, userDetails.getUser());
        if (success) {
            return "redirect:/rider/dashboard?success=job_accepted";
        }
        return "redirect:/rider/dashboard?error=job_already_taken_by_another_rider";
    }

    @PostMapping("/delivery/pickedup/{orderId}")
    public String markAsPickedUp(@PathVariable Long orderId) {
        orderWorkflowService.markAsPickedUp(orderId);
        return "redirect:/rider/dashboard?success=picked_up";
    }

    // Legacy endpoint - Rider delivers and inputs Patient's OTP
    @PostMapping("/delivery/verify/{orderId}")
    public String verifyDelivery(@PathVariable Long orderId, @RequestParam("otpCode") String otpCode) {
        boolean isSuccess = orderWorkflowService.verifyDeliveryCodeAndComplete(orderId, otpCode);
        if (isSuccess) {
            return "redirect:/rider/dashboard?success=delivery_completed_money_earned";
        }
        return "redirect:/rider/dashboard?error=invalid_code";
    }

    // Debug endpoint to check authentication status
    @GetMapping("/debug/auth-status")
    @ResponseBody
    public Map<String, Object> checkAuthStatus(@AuthenticationPrincipal CustomUserDetails userDetails) {
        Map<String, Object> response = new HashMap<>();

        if (userDetails == null) {
            response.put("authenticated", false);
            response.put("error", "No authentication principal found");
            return response;
        }

        User user = userDetails.getUser();
        if (user == null) {
            response.put("authenticated", false);
            response.put("error", "User object is null");
            return response;
        }

        response.put("authenticated", true);
        response.put("userId", user.getId());
        response.put("username", user.getName());
        response.put("mobileNumber", user.getMobileNumber());
        response.put("role", user.getRole());
        response.put("isBanned", user.isBanned());
        response.put("authorities", userDetails.getAuthorities().toString());
        response.put("accountNonLocked", userDetails.isAccountNonLocked());
        response.put("enabled", userDetails.isEnabled());

        return response;
    }
}