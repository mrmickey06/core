package com.pulsegrid.controller;

import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.SendTo;
import org.springframework.stereotype.Controller;

import com.pulsegrid.dto.RiderLocationDto;
import com.pulsegrid.service.RiderLocationService;

@Controller
public class LocationController {

    private final RiderLocationService riderLocationService;

    public LocationController(RiderLocationService riderLocationService) {
        this.riderLocationService = riderLocationService;
    }

    @MessageMapping("/rider-status")
    @SendTo("/topic/global-riders")
    public RiderLocationDto broadcastRiderLocation(RiderLocationDto locationDto) {
        // Persist location to database and broadcast to all topics
        riderLocationService.updateRiderLocation(locationDto);
        return locationDto;
    }

    @MessageMapping("/rider-location-update")
    public void updateRiderLocation(RiderLocationDto locationDto) {
        // Alternative endpoint - persists and broadcasts
        riderLocationService.updateRiderLocation(locationDto);
    }
}