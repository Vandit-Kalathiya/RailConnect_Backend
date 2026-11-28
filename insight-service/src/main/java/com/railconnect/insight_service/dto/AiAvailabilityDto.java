package com.railconnect.insight_service.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Minimal, public-safe view of AI availability.
 * <p>
 * Deliberately omits provider names, model identifiers and internal pipeline details: this DTO
 * backs a public endpoint, and disclosing which models or infrastructure are in use aids
 * targeted abuse without helping a passenger. Operators get
 * {@link AiProviderStatusDto} from the role-protected diagnostics endpoint instead.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AiAvailabilityDto {

    /** True when at least one AI provider is configured and usable right now. */
    private boolean available;

    /** Coarse status: AVAILABLE, DEGRADED or UNAVAILABLE. Never names a specific provider. */
    private String status;
}
