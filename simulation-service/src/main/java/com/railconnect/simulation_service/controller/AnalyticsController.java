package com.railconnect.simulation_service.controller;

import com.railconnect.simulation_service.analytics.energy.EnergyAnalyticsService;
import com.railconnect.simulation_service.analytics.energy.EnergyMetrics;
import com.railconnect.simulation_service.analytics.otp.OTPAnalyticsService;
import com.railconnect.simulation_service.analytics.otp.OTPMetrics;
import com.railconnect.simulation_service.analytics.postmortem.PostMortemEngine;
import com.railconnect.simulation_service.analytics.postmortem.PostMortemReport;
import com.railconnect.simulation_service.analytics.postmortem.ScenarioComparisonResult;
import com.railconnect.simulation_service.controller.dto.CompareScenariosRequest;
import com.railconnect.common.annotation.RequireRoles;
import com.railconnect.common.constant.SecurityConstants;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/simulations")
@RequiredArgsConstructor
@RequireRoles({SecurityConstants.ROLE_ADMIN, SecurityConstants.ROLE_OPERATOR, SecurityConstants.ROLE_ANALYST})
public class AnalyticsController {

    private final OTPAnalyticsService otpAnalyticsService;
    private final EnergyAnalyticsService energyAnalyticsService;
    private final PostMortemEngine postMortemEngine;

    @GetMapping("/{id}/analytics/otp")
    public ResponseEntity<OTPMetrics> getOTPMetrics(@PathVariable UUID id) {
        return ResponseEntity.ok(otpAnalyticsService.calculateOTPMetrics(id));
    }

    @GetMapping("/{id}/analytics/energy")
    public ResponseEntity<EnergyMetrics> getEnergyMetrics(@PathVariable UUID id) {
        return ResponseEntity.ok(energyAnalyticsService.calculateEnergyMetrics(id));
    }

    @GetMapping("/{id}/analytics/post-mortem")
    public ResponseEntity<PostMortemReport> getPostMortemReport(@PathVariable UUID id) {
        return ResponseEntity.ok(postMortemEngine.generateReport(id));
    }

    @PostMapping("/compare")
    public ResponseEntity<ScenarioComparisonResult> compareScenarios(@Valid @RequestBody CompareScenariosRequest request) {
        return ResponseEntity.ok(postMortemEngine.compareScenarios(
                request.baselineSimulationId(), request.comparisonSimulationId()));
    }
}
