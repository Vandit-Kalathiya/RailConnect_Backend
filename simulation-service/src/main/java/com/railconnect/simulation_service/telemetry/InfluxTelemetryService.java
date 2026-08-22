package com.railconnect.simulation_service.telemetry;

import com.influxdb.client.InfluxDBClient;
import com.influxdb.client.InfluxDBClientFactory;
import com.influxdb.client.WriteApiBlocking;
import com.influxdb.client.domain.WritePrecision;
import com.influxdb.client.write.Point;
import com.railconnect.simulation_service.domain.simulation.ClockMode;
import com.railconnect.simulation_service.simulation.state.TrainRuntimeState;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;

@Service
@Slf4j
public class InfluxTelemetryService {

    @Value("${influxdb.url:http://localhost:8086}")
    private String url;

    @Value("${influxdb.token:railconnect-token}")
    private String token;

    @Value("${influxdb.org:railconnect}")
    private String influxOrg;

    @Value("${influxdb.bucket:railconnect_telemetry}")
    private String bucket;

    @Value("${influxdb.enabled:false}")
    private boolean enabled;

    private InfluxDBClient influxDBClient;

    @PostConstruct
    public void init() {
        if (enabled) {
            try {
                this.influxDBClient = InfluxDBClientFactory.create(url, token.toCharArray(), influxOrg, bucket);
                log.info("InfluxDB telemetry client connected to org={}, bucket={}", influxOrg, bucket);
            } catch (Exception e) {
                log.warn("Failed to initialize InfluxDB client: {}", e.getMessage());
            }
        }
    }

    public void recordTrainTelemetry(UUID simulationId, TrainRuntimeState state) {
        if (!enabled || influxDBClient == null || state == null || simulationId == null) {
            return;
        }

        try {
            Point point = Point.measurement("train_telemetry")
                    .addTag("simulation_id", simulationId.toString())
                    .addTag("train_number", state.getTrainNumber() != null ? state.getTrainNumber() : "UNKNOWN")
                    .addTag("state", state.getState() != null ? state.getState().name() : "UNKNOWN")
                    .addTag("section_id", state.getCurrentSectionId() != null ? state.getCurrentSectionId().toString() : "NONE")
                    .addField("speed_kmh", state.getCurrentSpeedKmh())
                    .addField("percent_complete", state.getPercentThroughSection())
                    .addField("delay_minutes", state.getDelayMinutes())
                    .addField("latitude", state.getLatitude())
                    .addField("longitude", state.getLongitude())
                    .addField("priority", state.getCurrentPriority())
                    .time(Instant.now(), WritePrecision.MS);

            WriteApiBlocking writeApi = influxDBClient.getWriteApiBlocking();
            writeApi.writePoint(bucket, influxOrg, point);
        } catch (Exception e) {
            log.debug("Could not write train telemetry to InfluxDB: {}", e.getMessage());
        }
    }

    public void recordSimulationPerformance(UUID simulationId, ClockMode mode, int activeTrains, long tickDurationNanos, long lagMs) {
        if (!enabled || influxDBClient == null || simulationId == null) {
            return;
        }

        try {
            Point point = Point.measurement("simulation_performance")
                    .addTag("simulation_id", simulationId.toString())
                    .addTag("clock_mode", mode != null ? mode.name() : "UNKNOWN")
                    .addField("active_trains", activeTrains)
                    .addField("tick_duration_ms", tickDurationNanos / 1_000_000.0)
                    .addField("lag_ms", lagMs)
                    .time(Instant.now(), WritePrecision.MS);

            WriteApiBlocking writeApi = influxDBClient.getWriteApiBlocking();
            writeApi.writePoint(bucket, influxOrg, point);
        } catch (Exception e) {
            log.debug("Could not write simulation metrics to InfluxDB: {}", e.getMessage());
        }
    }

    @PreDestroy
    public void close() {
        if (influxDBClient != null) {
            try {
                influxDBClient.close();
            } catch (Exception ignored) {}
        }
    }

    public boolean isEnabled() {
        return enabled;
    }
}
