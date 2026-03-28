package com.pulsegrid.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import com.pulsegrid.entity.User;
import com.pulsegrid.repository.UserRepository;

@Controller
@RequestMapping("/admin")
public class AdminDashboardController {

    private final UserRepository userRepository;

    public AdminDashboardController(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @GetMapping("/dashboard")
    public String adminDashboard(Model model) {
        model.addAttribute("allUsers", userRepository.findAll());
        return "admin/admin_dashboard";
    }

    @PostMapping("/user/toggle-ban/{id}")
    public String toggleUserBan(@PathVariable Long id) {
        User user = userRepository.findById(id).orElseThrow();
        user.setBanned(!user.isBanned()); // Flip the boolean
        userRepository.save(user);
        return "redirect:/admin/dashboard?success=status_updated";
    }
}