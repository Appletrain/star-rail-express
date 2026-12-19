package io.wifi.starrailexpress.contract.role;

/** Server player with an ephemeral identity. The player list never reads or writes its playerdata. */
public interface TransientDummyMarker {
    void prepareSpawn();
}
