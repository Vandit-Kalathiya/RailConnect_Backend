package com.railconnect.insight_service.station;

import com.railconnect.common.annotation.RequireRoles;
import com.railconnect.common.constant.SecurityConstants;
import com.railconnect.common.context.CorrelationContext;
import com.railconnect.common.dto.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

/**
 * Station intelligence endpoints (T14 / Notion Feature 11).
 * <p>
 * Read endpoints are public: station facilities are not passenger-specific, and requiring a login to
 * ask whether a station has a lift would serve no security purpose.
 * <p>
 * Writes are restricted to ADMIN and OPERATOR, because recording a facility fact is an operational
 * assertion that passengers will rely on.
 */
@RestController
@RequestMapping("/api/v1/ai/stations")
public class StationIntelligenceController {

    private final StationIntelligenceService stationIntelligenceService;

    public StationIntelligenceController(StationIntelligenceService stationIntelligenceService) {
        this.stationIntelligenceService = stationIntelligenceService;
    }

    /** Full intelligence for a station: canonical identity, facilities with trust state, alerts. */
    @GetMapping("/{code}/intelligence")
    public ResponseEntity<ApiResponse<StationIntelligenceDto>> getIntelligence(@PathVariable String code) {
        return stationIntelligenceService.getIntelligence(code)
                .map(dto -> ResponseEntity.ok(ApiResponse.success(dto,
                        "Station intelligence retrieved", CorrelationContext.getCorrelationId())))
                .orElseGet(() -> ResponseEntity.status(404).body(ApiResponse.error("STATION_NOT_FOUND",
                        "No station matched '" + code + "'.", CorrelationContext.getCorrelationId())));
    }

    /** Just the facility list, for callers that do not need the whole intelligence payload. */
    @GetMapping("/{code}/facilities")
    public ResponseEntity<ApiResponse<List<StationFacilityDto>>> getFacilities(@PathVariable String code) {
        return stationIntelligenceService.getIntelligence(code)
                .map(dto -> ResponseEntity.ok(ApiResponse.success(dto.facilities(),
                        "Station facilities retrieved", CorrelationContext.getCorrelationId())))
                .orElseGet(() -> ResponseEntity.status(404).body(ApiResponse.error("STATION_NOT_FOUND",
                        "No station matched '" + code + "'.", CorrelationContext.getCorrelationId())));
    }

    /**
     * Live alerts for a station.
     * <p>
     * Always returns an empty list today because no authoritative station alert feed exists. The
     * response says so explicitly via {@code alertsAvailable} rather than implying "no alerts".
     */
    @GetMapping("/{code}/alerts")
    public ResponseEntity<ApiResponse<StationAlertsDto>> getAlerts(@PathVariable String code) {
        return stationIntelligenceService.getIntelligence(code)
                .map(dto -> ResponseEntity.ok(ApiResponse.success(
                        new StationAlertsDto(dto.stationCode(), dto.alerts(), dto.alertsAvailable(), dto.asOf()),
                        "Station alerts retrieved", CorrelationContext.getCorrelationId())))
                .orElseGet(() -> ResponseEntity.status(404).body(ApiResponse.error("STATION_NOT_FOUND",
                        "No station matched '" + code + "'.", CorrelationContext.getCorrelationId())));
    }

    /** Records or updates a facility fact. Requires a source so the fact can be evaluated for trust. */
    @PostMapping("/{code}/facilities")
    @RequireRoles({SecurityConstants.ROLE_ADMIN, SecurityConstants.ROLE_OPERATOR})
    public ResponseEntity<ApiResponse<StationFacilityDto>> recordFacility(
            @PathVariable String code,
            @Valid @RequestBody RecordFacilityRequest request) {

        StationFacilityEntity saved = stationIntelligenceService.recordFacility(
                code.toUpperCase(java.util.Locale.ROOT), request.category(), request.status(),
                request.detail(), request.source(), request.owner(),
                request.validFrom(), request.validTo());

        StationFacilityDto dto = new StationFacilityDto(saved.getCategory(), saved.getStatus(),
                saved.getDetail(), saved.getSource(), saved.getOwner(), saved.getVerifiedAt(),
                saved.getValidTo(), saved.getUpdatedAt());
        return ResponseEntity.ok(ApiResponse.success(dto, "Facility recorded",
                CorrelationContext.getCorrelationId()));
    }

    /** Registers an alias so a colloquial name resolves to the canonical code. */
    @PostMapping("/aliases")
    @RequireRoles({SecurityConstants.ROLE_ADMIN, SecurityConstants.ROLE_OPERATOR})
    public ResponseEntity<ApiResponse<AliasView>> addAlias(@Valid @RequestBody AddAliasRequest request) {
        StationAliasEntity saved = stationIntelligenceService.addAlias(request.alias(), request.stationCode());
        return ResponseEntity.ok(ApiResponse.success(
                new AliasView(saved.getAlias(), saved.getStationCode()),
                "Alias registered", CorrelationContext.getCorrelationId()));
    }

    /** Alerts plus an explicit statement of whether a feed was reachable. */
    public record StationAlertsDto(String stationCode, List<StationAlertDto> alerts,
                                   boolean alertsAvailable, Instant asOf) {
    }

    /** A registered alias. */
    public record AliasView(String alias, String stationCode) {
    }

    /** Facility assertion. {@code source} is required: an unsourced fact cannot be trusted. */
    public record RecordFacilityRequest(
            @NotNull FacilityCategory category,
            @NotNull FactStatus status,
            String detail,
            @NotBlank String source,
            String owner,
            Instant validFrom,
            Instant validTo) {
    }

    /** Alias registration. */
    public record AddAliasRequest(@NotBlank String alias, @NotBlank String stationCode) {
    }
}
