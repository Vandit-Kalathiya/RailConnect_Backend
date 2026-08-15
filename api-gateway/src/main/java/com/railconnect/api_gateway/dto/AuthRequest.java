package com.railconnect.api_gateway.dto;

import java.util.List;

public class AuthRequest {
    private String email;
    private String password;
    private String userId;
    private List<String> roles;

    public AuthRequest() {}

    public AuthRequest(String email, String password, String userId, List<String> roles) {
        this.email = email;
        this.password = password;
        this.userId = userId;
        this.roles = roles;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public List<String> getRoles() {
        return roles;
    }

    public void setRoles(List<String> roles) {
        this.roles = roles;
    }
}
