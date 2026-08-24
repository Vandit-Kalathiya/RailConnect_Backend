package com.railconnect.insight_service.engagement.delivery;

/** Delivery channel (08) - in-app is delivered directly by this module over WebSocket; the rest always go through Notification Service. */
public enum Channel {
    IN_APP,
    PUSH,
    EMAIL,
    SMS
}
