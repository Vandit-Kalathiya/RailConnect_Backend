package com.railconnect.notification_service.security;

import java.security.Principal;
import java.util.List;

public class StompPrincipal implements Principal {

    private final String name; // userId
    private final String email;
    private final List<String> roles;

    public StompPrincipal(String name, String email, List<String> roles) {
        this.name = name;
        this.email = email;
        this.roles = roles != null ? roles : List.of();
    }

    @Override
    public String getName() {
        return name;
    }

    public String getEmail() {
        return email;
    }

    public List<String> getRoles() {
        return roles;
    }

    @Override
    public String toString() {
        return "StompPrincipal{userId='" + name + "', email='" + email + "', roles=" + roles + "}";
    }
}
