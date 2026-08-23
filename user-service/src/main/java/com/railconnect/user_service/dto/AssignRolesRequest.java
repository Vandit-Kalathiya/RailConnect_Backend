package com.railconnect.user_service.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Set;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AssignRolesRequest {

    @NotEmpty(message = "Roles set cannot be empty")
    private Set<String> roles;

    @Size(max = 255, message = "Reason cannot exceed 255 characters")
    private String reason;

    public AssignRolesRequest(Set<String> roles) {
        this.roles = roles;
    }
}
