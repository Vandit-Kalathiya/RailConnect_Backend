package com.railconnect.insight_service.alternative;

import com.railconnect.insight_service.ai.config.AiProperties;
import org.springframework.stereotype.Service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

/**
 * Conditional assisted rebooking (T20 / Notion Feature 04).
 * <p>
 * <b>The T20 gate resolved to Explore / Official Handoff mode.</b> The pre-check inspected
 * booking-service and payment-service for the three capabilities the orchestration path requires:
 * <table>
 *   <caption>Gate findings</caption>
 *   <tr><th>Required</th><th>Found</th></tr>
 *   <tr><td>Idempotent rebooking / exchange</td>
 *       <td><b>Absent.</b> booking-service exposes create, confirm and cancel only; there is no
 *           rebook, exchange, swap or modify operation anywhere in the service.</td></tr>
 *   <tr><td>Atomic inventory swap</td>
 *       <td><b>Absent.</b> No operation releases one allocation and takes another as a unit.</td></tr>
 *   <tr><td>Refund / fare-difference reconciliation</td>
 *       <td><b>Partial.</b> Refunds are idempotent and state-machined, but there is no concept of a
 *           fare difference between two bookings.</td></tr>
 * </table>
 * <p>
 * The gate therefore fails, and the specification's instruction is explicit: keep Feature 04 in
 * handoff mode. This service builds a deep link into the existing booking flow with the verified
 * train, date and class pre-filled.
 * <p>
 * <b>Why not implement the state machine anyway.</b> The
 * {@code PREVIEW → CONFIRM → REVALIDATE → SUBMIT → RECONCILE} flow exists to make a write safe. With
 * no exchange endpoint to SUBMIT to, and no atomic swap to make it correct, every step after
 * REVALIDATE would be simulated. A rebooking that appears to succeed while leaving the passenger
 * holding two bookings — or none — is materially worse than a link to the flow that actually works.
 * The honest deliverable is the link.
 */
@Service
public class RebookingHandoffService {

    private final String bookingFlowBaseUrl;

    public RebookingHandoffService(AiProperties aiProperties) {
        this.bookingFlowBaseUrl = aiProperties.getClients().getBookingServiceUrl();
    }

    /**
     * Builds a handoff to the existing booking flow.
     * <p>
     * The parameters are the ones already verified against the catalog, so the passenger does not
     * re-enter them and cannot be handed off to a search for a train that does not exist.
     */
    public Handoff buildHandoff(String trainNumber, String travelDate, String travelClass,
                                String origin, String destination) {
        // Reject a malformed date here rather than passing it through: a handoff with an invalid date
        // would drop the passenger into a search that silently returns nothing.
        if (travelDate == null || travelDate.isBlank()) {
            return Handoff.rejected("A travel date is required to prepare a booking handoff.");
        }
        try {
            LocalDate.parse(travelDate);
        } catch (Exception ex) {
            return Handoff.rejected("The travel date must be in yyyy-MM-dd format.");
        }
        if (trainNumber == null || trainNumber.isBlank()) {
            return Handoff.rejected("A train number is required to prepare a booking handoff.");
        }

        StringBuilder url = new StringBuilder(bookingFlowBaseUrl)
                .append("/api/v1/bookings/search")
                .append("?trainNumber=").append(encode(trainNumber))
                .append("&travelDate=").append(encode(travelDate));
        if (travelClass != null && !travelClass.isBlank()) {
            url.append("&travelClass=").append(encode(travelClass));
        }
        if (origin != null && !origin.isBlank()) {
            url.append("&origin=").append(encode(origin));
        }
        if (destination != null && !destination.isBlank()) {
            url.append("&destination=").append(encode(destination));
        }

        return new Handoff(true, url.toString(), Mode.OFFICIAL_HANDOFF,
                "Continue in the booking flow to complete this change. RailConnect does not modify "
                        + "an existing booking automatically; the change is made in the standard flow.",
                null);
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    /** How a rebooking is offered. */
    public enum Mode {
        /** A deep link into the existing booking flow. The only mode the platform supports today. */
        OFFICIAL_HANDOFF,
        /** Server-orchestrated rebooking. Not implemented: the write APIs do not exist. */
        ASSISTED_ORCHESTRATION
    }

    /** A prepared handoff, or a rejection explaining what was missing. */
    public record Handoff(boolean available, String url, Mode mode, String message, String rejectionReason) {

        static Handoff rejected(String reason) {
            return new Handoff(false, null, Mode.OFFICIAL_HANDOFF, null, reason);
        }
    }
}
