package com.railconnect.train_catalog_service.event;

public interface InventoryEventPublisher {
    void publishSeatHeld(String holdReference, Object payload);
    void publishSeatReleased(String holdReference, Object payload);
    void publishSeatConfirmed(String pnr, Object payload);
    void publishRACPromoted(String pnr, Object payload);
    void publishWaitlistPromoted(String pnr, Object payload);
}
