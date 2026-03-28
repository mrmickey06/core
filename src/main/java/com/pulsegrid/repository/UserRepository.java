package com.pulsegrid.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.pulsegrid.entity.User;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {
    
    Optional<User> findByMobileNumber(String mobileNumber);
    
    boolean existsByMobileNumber(String mobileNumber);
    
    // THIS IS THE LINE THAT FIXES YOUR SEVERITY 8 ERROR!
    List<User> findByFacilityName(String facilityName);
}