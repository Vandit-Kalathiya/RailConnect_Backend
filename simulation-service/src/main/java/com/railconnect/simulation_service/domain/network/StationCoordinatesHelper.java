package com.railconnect.simulation_service.domain.network;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * High-precision Indian Railways station GPS coordinates lookup.
 * Covers major junctions, metro termini, and key high-speed/express corridors.
 */
public final class StationCoordinatesHelper {

    private static final Map<String, Coordinate> COORDINATES = new HashMap<>();

    public record Coordinate(double latitude, double longitude) {}

    static {
        // Western Railway & Mumbai - Ahmedabad High Speed Corridor
        register("MMCT", 18.9696, 72.8193); // Mumbai Central
        register("BVI", 19.2288, 72.8569);  // Borivali
        register("PLG", 19.6967, 72.7655);  // Palghar
        register("DRD", 19.9972, 72.7533);  // Dahanu Road
        register("VAPI", 20.3712, 72.9042); // Vapi
        register("BL", 20.6105, 72.9342);   // Valsad
        register("NVS", 20.9467, 72.9278);  // Navsari
        register("ST", 21.2049, 72.8406);   // Surat
        register("BH", 21.7051, 72.9959);   // Bharuch Junction
        register("BRC", 22.3107, 73.1812);  // Vadodara Junction
        register("ANND", 22.5645, 72.9289); // Anand Junction
        register("ND", 22.6916, 72.8634);   // Nadiad Junction
        register("ADI", 23.0225, 72.5714);  // Ahmedabad Junction
        register("GNC", 23.2356, 72.6468);  // Gandhinagar Capital
        register("SBT", 23.0763, 72.5857);  // Sabarmati Junction

        // Northern & Central Corridors
        register("NDLS", 28.6139, 77.2090); // New Delhi
        register("NZM", 28.5888, 77.2533);  // Hazrat Nizamuddin
        register("DLI", 28.6609, 77.2274);  // Old Delhi
        register("ANVT", 28.6508, 77.3153); // Anand Vihar Terminal
        register("MTJ", 27.4924, 77.6737);  // Mathura Junction
        register("AGC", 27.1593, 78.0074);  // Agra Cantt
        register("GWL", 26.2183, 78.1828);  // Gwalior Junction
        register("VGLJ", 25.4484, 78.5685); // VGL Jhansi
        register("BPL", 23.2599, 77.4126);  // Bhopal Junction
        register("ET", 22.6139, 77.7634);   // Itarsi Junction
        register("NGP", 21.1528, 79.0882);  // Nagpur Junction
        register("CNB", 26.4539, 80.3512);  // Kanpur Central
        register("LKO", 26.8322, 80.9234);  // Lucknow Charbagh
        register("PRYJ", 25.4358, 81.8463); // Prayagraj Junction
        register("DDU", 25.2818, 83.1207);  // Pt. Deen Dayal Upadhyaya
        register("PNBE", 25.6022, 85.1376); // Patna Junction
        register("HWH", 22.5830, 88.3426);  // Howrah Junction
        register("SDAH", 22.5697, 88.3713); // Sealdah

        // Western - Northern Trunk (Kota Corridor)
        register("BTE", 27.2173, 77.4900);  // Bharatpur Junction
        register("SWM", 25.9928, 76.3686);  // Sawai Madhopur Junction
        register("KOTA", 25.1800, 75.8300); // Kota Junction
        register("RMA", 24.6333, 75.8000);  // Ramganj Mandi
        register("BWM", 24.5167, 75.8333);  // Bhawani Mandi
        register("SGZ", 24.1667, 75.6667);  // Shamgarh
        register("NAD", 23.4500, 75.3167);  // Nagda Junction
        register("RTM", 23.3340, 75.0370);  // Ratlam Junction
        register("DHD", 22.8333, 74.2500);  // Dahod
        register("GDA", 22.7500, 73.6167);  // Godhra Junction

        // Southern & Eastern Corridors
        register("CSMT", 18.9398, 72.8355); // Chhatrapati Shivaji Maharaj Terminus
        register("DR", 19.0178, 72.8478);   // Dadar
        register("TNA", 19.1860, 72.9759);  // Thane
        register("KYN", 19.2437, 73.1355);  // Kalyan Junction
        register("PUNE", 18.5284, 73.8739); // Pune Junction
        register("MAS", 13.0827, 80.2707);  // Chennai Central
        register("SBC", 12.9781, 77.5696);  // KSR Bengaluru
        register("SC", 17.4399, 78.5017);   // Secunderabad Junction
        register("HYB", 17.3920, 78.4690);  // Hyderabad Deccan
        register("GKP", 26.7606, 83.3732);  // Gorakhpur Junction
        register("JAT", 32.7060, 74.8800);  // Jammu Tawi
        register("SVDK", 32.9912, 74.9535); // Shri Mata Vaishno Devi Katra
        register("ASR", 31.6340, 74.8723);  // Amritsar Junction
        register("CDG", 30.7046, 76.8277);  // Chandigarh
        register("JP", 26.9196, 75.7878);   // Jaipur Junction
    }

    private static void register(String code, double lat, double lon) {
        COORDINATES.put(code.toUpperCase(), new Coordinate(lat, lon));
    }

    public static Coordinate getCoordinate(String stationCode) {
        if (stationCode == null) {
            return new Coordinate(28.6139, 77.2090); // Default New Delhi
        }
        Coordinate coord = COORDINATES.get(stationCode.toUpperCase());
        if (coord != null) {
            return coord;
        }
        // Fallback deterministic coordinates within India bounding box based on station hash
        int hash = Math.abs(stationCode.toUpperCase().hashCode());
        double pseudoLat = 18.0 + (hash % 1000) * 0.012; // Range ~18.0 to 30.0 N
        double pseudoLon = 72.0 + ((hash / 1000) % 1000) * 0.015; // Range ~72.0 to 87.0 E
        return new Coordinate(pseudoLat, pseudoLon);
    }

    public static Map<String, Coordinate> getAllKnownCoordinates() {
        return Collections.unmodifiableMap(COORDINATES);
    }

    private StationCoordinatesHelper() {}
}
