package com.pulsegrid.controller;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import com.pulsegrid.dto.AssignRiderDto;
import com.pulsegrid.dto.RiderLocationDto;
import com.pulsegrid.entity.Inventory;
import com.pulsegrid.entity.User;
import com.pulsegrid.repository.InventoryRepository;
import com.pulsegrid.repository.OrderRequestRepository;
import com.pulsegrid.repository.UserRepository;
import com.pulsegrid.security.CustomUserDetails;
import com.pulsegrid.service.OrderAssignmentService;
import com.pulsegrid.service.OrderWorkflowService;
import com.pulsegrid.service.RiderLocationService;

@Controller
@RequestMapping("/facility")
public class FacilityDashboardController {

    private final OrderRequestRepository orderRepository;
    private final OrderWorkflowService orderWorkflowService;
    private final InventoryRepository inventoryRepository;
    private final UserRepository userRepository;
    private final RiderLocationService riderLocationService;
    private final OrderAssignmentService orderAssignmentService;

    public FacilityDashboardController(
            OrderRequestRepository orderRepository,
            OrderWorkflowService orderWorkflowService,
            InventoryRepository inventoryRepository,
            UserRepository userRepository,
            RiderLocationService riderLocationService,
            OrderAssignmentService orderAssignmentService) {
        this.orderRepository = orderRepository;
        this.orderWorkflowService = orderWorkflowService;
        this.inventoryRepository = inventoryRepository;
        this.userRepository = userRepository;
        this.riderLocationService = riderLocationService;
        this.orderAssignmentService = orderAssignmentService;
    }

    @GetMapping("/dashboard")
    public String viewDashboard(@AuthenticationPrincipal CustomUserDetails userDetails, Model model) {
        User facility = userDetails.getUser();
        model.addAttribute("facility", facility);

        // Show urgent orders that no one has claimed yet
        model.addAttribute("urgentBroadcasts", orderRepository.findByIsUrgentTrueAndFacilityIsNullOrderByOrderTimeAsc());

        // Show orders belonging to this specific facility
        model.addAttribute("myOrders", orderRepository.findByFacilityOrderByOrderTimeDesc(facility));

        // Show orders that are ready for rider assignment
        model.addAttribute("activeOrders", orderRepository.findByFacilityAndStatusOrderByOrderTimeDesc(facility, "READY_FOR_PICKUP"));

        // Show facility's live inventory
        model.addAttribute("inventory", inventoryRepository.findByFacility(facility));

        return "facility/facility_dashboard";
    }

    // Get nearby riders within 5km radius (AJAX endpoint)
    @GetMapping("/nearby-riders")
    @ResponseBody
    public List<RiderLocationDto> getNearbyRiders(@AuthenticationPrincipal CustomUserDetails userDetails) {
        User facility = userDetails.getUser();
        if (facility.getLatitude() == null || facility.getLongitude() == null) {
            // If facility has no location, return all available riders
            return riderLocationService.getAllAvailableRiders();
        }
        // Get riders within 5km radius
        return riderLocationService.getRidersNearby(facility.getLatitude(), facility.getLongitude(), 5.0);
    }

    // Get all available riders regardless of location (for facilities without coordinates)
    @GetMapping("/all-available-riders")
    @ResponseBody
    public List<RiderLocationDto> getAllAvailableRiders() {
        return riderLocationService.getAllAvailableRiders();
    }

    // Send order request to a specific rider via WebSocket
    @PostMapping("/order/request-rider")
    @ResponseBody
    public Map<String, Object> requestRider(
            @RequestParam Long orderId,
            @RequestParam Long riderId,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        Map<String, Object> response = new HashMap<>();
        try {
            orderAssignmentService.sendOrderRequestToRider(orderId, riderId);
            response.put("success", true);
            response.put("message", "Order request sent to rider");
        } catch (Exception e) {
            response.put("success", false);
            response.put("message", "Failed to send request: " + e.getMessage());
        }
        return response;
    }

    @PostMapping("/order/claim/{orderId}")
    public String claimOrder(@PathVariable Long orderId, @AuthenticationPrincipal CustomUserDetails userDetails) {
        boolean success = orderWorkflowService.claimUrgentOrder(orderId, userDetails.getUser());
        if (!success) return "redirect:/facility/dashboard?error=already_claimed";
        return "redirect:/facility/dashboard?success=claimed";
    }

    // Facility clicks this to broadcast the job to Riders
    @PostMapping("/order/ready/{orderId}")
    public String markOrderReady(@PathVariable Long orderId) {
        orderWorkflowService.markReadyForPickup(orderId);
        return "redirect:/facility/dashboard?success=ready_for_pickup";
    }

    // Quick add for inventory
    @PostMapping("/inventory/add")
    public String addInventory(@RequestParam String itemName, @RequestParam Integer quantity, @RequestParam Double price, @AuthenticationPrincipal CustomUserDetails userDetails) {
        Inventory item = new Inventory();
        item.setFacility(userDetails.getUser());
        item.setItemName(itemName);
        item.setQuantity(quantity);
        item.setPrice(price);
        inventoryRepository.save(item);
        return "redirect:/facility/dashboard?success=inventory_updated";
    }

    @PostMapping("/order/assign-rider")
    public String assignRiderToOrder(@ModelAttribute AssignRiderDto assignRiderDto) {
        User rider = userRepository.findByMobileNumber(assignRiderDto.getRiderId()).orElse(null);
        if (rider != null) {
            orderWorkflowService.assignRiderAndDeductStock(assignRiderDto.getOrderId(), rider);
            return "redirect:/facility/dashboard?success=rider_assigned";
        }
        return "redirect:/facility/dashboard?error=rider_not_found";
    }

    @PostMapping("/order/assign-rider/{orderId}")
    public String assignRiderToOrder(@PathVariable Long orderId, @RequestParam Long riderId) {
        User rider = userRepository.findById(riderId).orElse(null);
        if (rider != null) {
            // Use the new OrderAssignmentService for WebSocket-based assignment
            orderAssignmentService.sendOrderRequestToRider(orderId, riderId);
            return "redirect:/facility/dashboard?success=rider_request_sent";
        }
        return "redirect:/facility/dashboard?error=rider_not_found";
    }
}
