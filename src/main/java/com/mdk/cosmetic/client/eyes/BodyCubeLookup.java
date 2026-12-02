package com.mdk.cosmetic.client.eyes;

/** Holds a deformed surface only for cuboids adjacent to an active articulation. */
public interface BodyCubeLookup {
    BodyRig.CubeGeometry mdk$cubeGeometry();
    void mdk$setCubeGeometry(BodyRig.CubeGeometry geometry);
}
