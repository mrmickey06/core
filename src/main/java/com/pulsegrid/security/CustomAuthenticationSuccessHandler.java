package com.pulsegrid.security;

import java.io.IOException;
import java.util.Collection;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
public class CustomAuthenticationSuccessHandler implements AuthenticationSuccessHandler {

   @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws IOException, ServletException {
        
        Collection<? extends GrantedAuthority> authorities = authentication.getAuthorities();
        String redirectUrl = "/";

        for (GrantedAuthority authority : authorities) {
            String role = authority.getAuthority();
            
            // Converted to a clean switch statement to clear the IDE hint
            switch (role) {
                case "ROLE_ADMIN" -> redirectUrl = "/admin/dashboard";
                case "ROLE_USER" -> redirectUrl = "/user/dashboard";
                case "ROLE_HOSPITAL", "ROLE_PHARMACY" -> redirectUrl = "/facility/dashboard";
                case "ROLE_RIDER" -> redirectUrl = "/rider/dashboard";
            }
            if (!redirectUrl.equals("/")) break; // Exit loop once we found the role
        }
        
        response.sendRedirect(redirectUrl);
    }
}