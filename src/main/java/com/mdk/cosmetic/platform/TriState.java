package com.mdk.cosmetic.platform;

public enum TriState {
    DEFAULT, TRUE, FALSE;

    public boolean isDefault() {
        return this == DEFAULT;
    }

    public boolean get() {
        return this == TRUE;
    }
}
