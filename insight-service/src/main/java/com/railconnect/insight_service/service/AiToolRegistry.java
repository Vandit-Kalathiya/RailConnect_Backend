package com.railconnect.insight_service.service;

import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

@Component
public class AiToolRegistry {

    public String searchTrainSchedules(String origin, String destination) {
        return String.format("[ToolResult: Found 3 trains from %s to %s. 1) 12951 Rajdhani Express (Dep: 16:55), 2) 12953 August Kranti (Dep: 17:15), 3) 12926 Paschim Express (Dep: 11:00)]",
                origin, destination);
    }

    public String checkSeatAvailability(String trainNumber, String travelClass) {
        return String.format("[ToolResult: Train %s Class %s has AVAILABLE-48 seats, RAC-12 seats]",
                trainNumber, travelClass);
    }

    public String checkPnrStatus(String pnr) {
        return String.format("[ToolResult: PNR %s is CONFIRMED on Train 12951 (NDLS->MMCT). Coach B2, Seat 24 (LOWER)]", pnr);
    }

    public String getStationDetails(String stationCode) {
        Map<String, String> stationMap = new HashMap<>();
        stationMap.put("NDLS", "New Delhi Railway Station (Zone: Northern Railway, 16 Platforms, Wi-Fi Available, Executive Lounge Available)");
        stationMap.put("MMCT", "Mumbai Central Railway Station (Zone: Western Railway, 5 Platforms, Pod Hotel, Wi-Fi Available)");
        stationMap.put("HWH", "Howrah Junction Railway Station (Zone: Eastern Railway, 23 Platforms, India's Largest Railway Complex)");
        stationMap.put("SBC", "KSR Bengaluru City Junction (Zone: South Western Railway, 10 Platforms)");

        return stationMap.getOrDefault(stationCode.toUpperCase(),
                String.format("Station Code: %s (Standard IRCTC Transit Hub with Passenger Amenities)", stationCode));
    }
}
