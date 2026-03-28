package com.pulsegrid.service;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.pulsegrid.dto.UserRegistrationDto;
import com.pulsegrid.entity.User;
import com.pulsegrid.repository.UserRepository;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    public void registerNewUser(UserRegistrationDto dto) {
        // Normalize mobile number (remove spaces, special characters)
        String normalizedMobileNumber = dto.getMobileNumber().replaceAll("[^0-9]", "");

        // Check if normalized mobile number already exists (check both raw and normalized versions)
        if (userRepository.existsByMobileNumber(normalizedMobileNumber) ||
            userRepository.existsByMobileNumber(dto.getMobileNumber())) {
            throw new RuntimeException("Mobile number already registered!");
        }

        User user = new User();
        user.setName(dto.getName());
        user.setMobileNumber(normalizedMobileNumber); // Use normalized mobile number
        user.setPassword(passwordEncoder.encode(dto.getPassword())); // Encrypt password
        user.setEmail(dto.getEmail());
        user.setAadharNo(dto.getAadharNo());
        user.setRole(dto.getRole());
        
        user.setFacilityName(dto.getFacilityName());
        user.setLicenseNumber(dto.getLicenseNumber());
        user.setLatitude(dto.getLatitude());
        user.setLongitude(dto.getLongitude());

        userRepository.save(user);
    }
}