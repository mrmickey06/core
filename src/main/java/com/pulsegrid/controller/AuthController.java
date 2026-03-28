package com.pulsegrid.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import com.pulsegrid.dto.UserRegistrationDto;
import com.pulsegrid.entity.Role;
import com.pulsegrid.service.UserService;

@Controller
public class AuthController {

    private final UserService userService;

    public AuthController(UserService userService) {
        this.userService = userService;
    }

    // Test template
    @GetMapping("/simple")
    public String simple() {
        return "simple";
    }

    // Test endpoint
    @GetMapping("/test")
    @ResponseBody
    public String test() {
        return "Controllers are working!";
    }

    // The 4-Tile Hub
    @GetMapping("/")
    public String index() {
        return "index";
    }

    // Unified Login Page
    @GetMapping("/login")
    public String login(@RequestParam(value = "role", required = false) String role, Model model) {
        model.addAttribute("targetRole", role); // Helps UI show specific messaging if needed
        return "auth/login";
    }

    // Unified Registration Page
    @GetMapping("/register")
    public String showRegistrationForm(@RequestParam(value = "role", required = false) String role, Model model) {
        UserRegistrationDto dto = new UserRegistrationDto();
        if (role != null) {
            dto.setRole(Role.valueOf(role.toUpperCase()));
        }
        model.addAttribute("userDto", dto);
        return "auth/register";
    }

    // Process Registration
    @PostMapping("/register")
    public String registerUser(@ModelAttribute("userDto") UserRegistrationDto userDto, Model model) {
        try {
            userService.registerNewUser(userDto);
            return "redirect:/login?success=true";
        } catch (Exception e) {
            // Show specific error message to user
            model.addAttribute("userDto", userDto);
            model.addAttribute("error", e.getMessage());
            return "auth/register";
        }
    }
}