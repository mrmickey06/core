package com.pulsegrid.dto;

public class AssignRiderDto {
    private Long orderId;
    private String riderId; // Using mobile number as the unique ID for simplicity

    // Default constructor
    public AssignRiderDto() {}

    // Getters and Setters
    public Long getOrderId() { return orderId; }
    public void setOrderId(Long orderId) { this.orderId = orderId; }

    public String getRiderId() { return riderId; }
    public void setRiderId(String riderId) { this.riderId = riderId; }
}