package com.railconnect.insight_service.telemetry;

import com.influxdb.client.InfluxDBClient;
import com.influxdb.client.InfluxDBClientFactory;
import com.influxdb.client.QueryApi;
import com.influxdb.query.FluxRecord;
import com.influxdb.query.FluxTable;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;

/**
 * Read-only access to the shared InfluxDB bucket that {@code simulation-service} writes
 * operational telemetry (delay, speed, dwell time) into. Aggregated summaries (never raw
 * points) are handed to the AI as prompt context for delay-risk reasoning.
 * <p>
 * Mirrors {@code simulation-service}'s {@code InfluxTelemetryService} write-side lifecycle
 * pattern (manual client bean, graceful no-op when disabled/unreachable).
 */
@Service
public class InfluxTelemetryQueryService {

    private static final Logger log = LoggerFactory.getLogger(InfluxTelemetryQueryService.class);

    @Value("${influxdb.url}")
    private String url;
    @Value("${influxdb.token}")
    private String token;
    @Value("${influxdb.org}")
    private String org;
    @Value("${influxdb.bucket}")
    private String bucket;
    @Value("${influxdb.enabled}")
    private boolean enabled;

    private InfluxDBClient influxDBClient;

    @PostConstruct
    public void init() {
        if (!enabled) {
            log.info("InfluxDB telemetry queries are disabled (influxdb.enabled=false).");
            return;
        }
        try {
            this.influxDBClient = InfluxDBClientFactory.create(url, token.toCharArray(), org, bucket);
        } catch (Exception ex) {
            log.warn("Failed to initialize InfluxDB client, telemetry-grounded predictions will be skipped: {}", ex.getMessage());
        }
    }

    @PreDestroy
    public void close() {
        if (influxDBClient != null) {
            influxDBClient.close();
        }
    }

    /** Average recorded delay (minutes) for a train over the last {@code windowHours}, if any telemetry exists. */
    public OptionalDouble averageRecentDelayMinutes(String trainNumber, int windowHours) {
        if (influxDBClient == null || trainNumber == null) {
            return OptionalDouble.empty();
        }
        String flux = """
                from(bucket: "%s")
                  |> range(start: -%dh)
                  |> filter(fn: (r) => r._measurement == "train_telemetry" and r.train_number == "%s" and r._field == "delay_minutes")
                  |> mean()
                """.formatted(bucket, windowHours, trainNumber);
        try {
            QueryApi queryApi = influxDBClient.getQueryApi();
            List<FluxTable> tables = queryApi.query(flux, org);
            return tables.stream()
                    .flatMap(t -> t.getRecords().stream())
                    .map(FluxRecord::getValue)
                    .filter(Double.class::isInstance)
                    .mapToDouble(v -> (Double) v)
                    .findFirst();
        } catch (Exception ex) {
            log.warn("InfluxDB telemetry query failed for train '{}': {}", trainNumber, ex.getMessage());
            return OptionalDouble.empty();
        }
    }

    public Optional<String> describeRecentDelayTrend(String trainNumber) {
        OptionalDouble avg = averageRecentDelayMinutes(trainNumber, 24);
        if (avg.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of("Historical telemetry (last 24h): average recorded delay for train %s is %.1f minutes."
                .formatted(trainNumber, avg.getAsDouble()));
    }
}
