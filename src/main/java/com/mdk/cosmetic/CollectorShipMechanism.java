package com.mdk.cosmetic;

import java.util.UUID;

/** Persistent installation identity, shared by all nine helm channels. */
public interface CollectorShipMechanism {
    UUID identity();
    long createdOrder();
    int slot();
    void assignSlot(int value);
}
