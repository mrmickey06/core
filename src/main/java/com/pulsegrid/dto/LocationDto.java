package com.pulsegrid.dto;

public class LocationDto {
    private Double lat;
    private Double lng;

    // Default constructor
    public LocationDto() {}

    // Getters and Setters
    public Double getLat() { return lat; }
    public void setLat(Double lat) { this.lat = lat; }

    public Double getLng() { return lng; }
    public void setLng(Double lng) { this.lng = lng; }
}