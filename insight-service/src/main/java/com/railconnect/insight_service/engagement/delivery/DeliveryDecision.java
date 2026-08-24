package com.railconnect.insight_service.engagement.delivery;

/** The outcome of {@code DeliveryGate.evaluate()} (08) - approved with a channel, or suppressed with a specific, logged reason. */
public record DeliveryDecision(boolean approved, Channel channel, SuppressionReason suppressionReason) {

    public static DeliveryDecision approved(Channel channel) {
        return new DeliveryDecision(true, channel, null);
    }

    public static DeliveryDecision suppressed(SuppressionReason reason) {
        return new DeliveryDecision(false, null, reason);
    }
}
