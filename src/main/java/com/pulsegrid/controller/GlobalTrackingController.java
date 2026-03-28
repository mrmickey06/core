package com.pulsegrid.controller;

import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.SendTo;
import org.springframework.stereotype.Controller;

import com.pulsegrid.dto.RiderLocationDto;

/**
 * Global Rider Radar Controller for real-time rider tracking.
 * Any online rider sends their location every 5 seconds.
 * All hospitals/facilities receive these updates to see nearby riders on the map.
 */
@Controller
public class GlobalTrackingController {

    /**
     * Receives rider location updates and broadcasts to all subscribers.
     * Riders send: { riderId, riderName, riderMobile, riderAadhar, latitude, longitude }
     *
     * @param locationDto The rider's current location data
     * @return The same location data broadcasted to all listeners
     */
    @MessageMapping("/update-rider-location")
    @SendTo("/topic/nearby-riders")
    public RiderLocationDto broadcastRiderLocation(RiderLocationDto locationDto) {
        // Simply forward the rider's location to all subscribed clients
        // This creates the "Rapido/Blinkit" effect where all riders appear on the map
        return locationDto;
    }
}
