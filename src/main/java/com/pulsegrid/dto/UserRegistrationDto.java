package com.pulsegrid.dto;

import com.pulsegrid.entity.Role;

public class UserRegistrationDto {
    private String name;
    private String mobileNumber;
    private String password;
    private String email;
    private String aadharNo;
    private Role role; // ADMIN, USER, HOSPITAL, or PHARMACY

    // Facility specific fields
    private String facilityName;
    private String licenseNumber;
    private Double latitude;
    private Double longitude;

    // Default constructor
    public UserRegistrationDto() {}

    // Getters and Setters
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getMobileNumber() { return mobileNumber; }
    public void setMobileNumber(String mobileNumber) { this.mobileNumber = mobileNumber; }

    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getAadharNo() { return aadharNo; }
    public void setAadharNo(String aadharNo) { this.aadharNo = aadharNo; }

    public Role getRole() { return role; }
    public void setRole(Role role) { this.role = role; }

    public String getFacilityName() { return facilityName; }
    public void setFacilityName(String facilityName) { this.facilityName = facilityName; }

    public String getLicenseNumber() { return licenseNumber; }
    public void setLicenseNumber(String licenseNumber) { this.licenseNumber = licenseNumber; }

    public Double getLatitude() { return latitude; }
    public void setLatitude(Double latitude) { this.latitude = latitude; }

    public Double getLongitude() { return longitude; }
    public void setLongitude(Double longitude) { this.longitude = longitude; }
}