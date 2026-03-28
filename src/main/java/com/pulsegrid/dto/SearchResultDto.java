package com.pulsegrid.dto;

public class SearchResultDto {
    private Long facilityId;
    private String facilityName;
    private Double facilityLat;
    private Double facilityLng;
    private String address; // or license number for now
    private String itemName;
    private Double price;
    private Integer availableQuantity;
    private Double distanceKm;

    // Default constructor
    public SearchResultDto() {}

    // Getters and Setters
    public Long getFacilityId() { return facilityId; }
    public void setFacilityId(Long facilityId) { this.facilityId = facilityId; }

    public String getFacilityName() { return facilityName; }
    public void setFacilityName(String facilityName) { this.facilityName = facilityName; }

    public Double getFacilityLat() { return facilityLat; }
    public void setFacilityLat(Double facilityLat) { this.facilityLat = facilityLat; }

    public Double getFacilityLng() { return facilityLng; }
    public void setFacilityLng(Double facilityLng) { this.facilityLng = facilityLng; }

    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }

    public String getItemName() { return itemName; }
    public void setItemName(String itemName) { this.itemName = itemName; }

    public Double getPrice() { return price; }
    public void setPrice(Double price) { this.price = price; }

    public Integer getAvailableQuantity() { return availableQuantity; }
    public void setAvailableQuantity(Integer availableQuantity) { this.availableQuantity = availableQuantity; }

    public Double getDistanceKm() { return distanceKm; }
    public void setDistanceKm(Double distanceKm) { this.distanceKm = distanceKm; }
}