package com.pulsegrid.dto;

public class RiderLocationDto {
    private String riderId;
    private String riderName;
    private String riderMobile;
    private String riderAadhar;
    private Double latitude;
    private Double longitude;
    private Double distanceKm;
    private boolean isBusy;

    // Default constructor
    public RiderLocationDto() {}

    // Getters and Setters
    public String getRiderId() { return riderId; }
    public void setRiderId(String riderId) { this.riderId = riderId; }

    public String getRiderName() { return riderName; }
    public void setRiderName(String riderName) { this.riderName = riderName; }

    public String getRiderMobile() { return riderMobile; }
    public void setRiderMobile(String riderMobile) { this.riderMobile = riderMobile; }

    public String getRiderAadhar() { return riderAadhar; }
    public void setRiderAadhar(String riderAadhar) { this.riderAadhar = riderAadhar; }

    public Double getLatitude() { return latitude; }
    public void setLatitude(Double latitude) { this.latitude = latitude; }

    public Double getLongitude() { return longitude; }
    public void setLongitude(Double longitude) { this.longitude = longitude; }

    public Double getDistanceKm() { return distanceKm; }
    public void setDistanceKm(Double distanceKm) { this.distanceKm = distanceKm; }

    public boolean isBusy() { return isBusy; }
    public void setBusy(boolean busy) { isBusy = busy; }
}
