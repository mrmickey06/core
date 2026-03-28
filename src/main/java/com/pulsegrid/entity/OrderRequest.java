package com.pulsegrid.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "orders")
public class OrderRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "patient_id", nullable = false)
    private User patient;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "facility_id")
    private User facility;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "rider_id")
    private User rider;

    @Column(nullable = false)
    private String requestedItem;

    private Integer quantity;
    private boolean isUrgent = false;
    private Double priorityFee = 0.0;
    private Double totalCost;

    // NEW: How much the Rider earns for this specific trip
    private Double deliveryFee = 0.0;

    private String deliveryCode;

    // Delivery location details
    private Double dropOffLatitude;
    private Double dropOffLongitude;

    // Receiver details (who will receive the delivery)
    private String receiverName;
    private String receiverPhone;

    // ZOMATO FLOW: PENDING -> ACCEPTED_BY_FACILITY -> READY_FOR_PICKUP -> IN_TRANSIT -> DELIVERED
    @Column(nullable = false)
    private String status = "PENDING";

    private LocalDateTime orderTime = LocalDateTime.now();

    // Default constructor
    public OrderRequest() {}

    // Getters and Setters
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public User getPatient() { return patient; }
    public void setPatient(User patient) { this.patient = patient; }

    public User getFacility() { return facility; }
    public void setFacility(User facility) { this.facility = facility; }

    public User getRider() { return rider; }
    public void setRider(User rider) { this.rider = rider; }

    public String getRequestedItem() { return requestedItem; }
    public void setRequestedItem(String requestedItem) { this.requestedItem = requestedItem; }

    public Integer getQuantity() { return quantity; }
    public void setQuantity(Integer quantity) { this.quantity = quantity; }

    public boolean isUrgent() { return isUrgent; }
    public void setUrgent(boolean urgent) { isUrgent = urgent; }

    public Double getPriorityFee() { return priorityFee; }
    public void setPriorityFee(Double priorityFee) { this.priorityFee = priorityFee; }

    public Double getTotalCost() { return totalCost; }
    public void setTotalCost(Double totalCost) { this.totalCost = totalCost; }

    public Double getDeliveryFee() { return deliveryFee; }
    public void setDeliveryFee(Double deliveryFee) { this.deliveryFee = deliveryFee; }

    public String getDeliveryCode() { return deliveryCode; }
    public void setDeliveryCode(String deliveryCode) { this.deliveryCode = deliveryCode; }

    public Double getDropOffLatitude() { return dropOffLatitude; }
    public void setDropOffLatitude(Double dropOffLatitude) { this.dropOffLatitude = dropOffLatitude; }

    public Double getDropOffLongitude() { return dropOffLongitude; }
    public void setDropOffLongitude(Double dropOffLongitude) { this.dropOffLongitude = dropOffLongitude; }

    public String getReceiverName() { return receiverName; }
    public void setReceiverName(String receiverName) { this.receiverName = receiverName; }

    public String getReceiverPhone() { return receiverPhone; }
    public void setReceiverPhone(String receiverPhone) { this.receiverPhone = receiverPhone; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public LocalDateTime getOrderTime() { return orderTime; }
    public void setOrderTime(LocalDateTime orderTime) { this.orderTime = orderTime; }
}