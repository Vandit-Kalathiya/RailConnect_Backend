package com.railconnect.user_service.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RoleDto {
    private String id;
    private String name;
    private String description;
    private int hierarchyLevel;
    private boolean isSystemRole;
    private Instant createdAt;
}
