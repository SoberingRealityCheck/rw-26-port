package net.shiroha233.roadweaver.features.path.pathlogic.core;

import net.shiroha233.roadweaver.planning.AtlasNetwork;

/** Which blocks of an old road the land has taken back. Same answer for a block in any generation order. */
final class RoadWear {
    private RoadWear() {}

    static boolean worn(long seed, int x, int z, double wear) {
        if (wear <= 0) return false;
        // long stretches are kept better or worse, with ragged patches inside them
        double stretch = AtlasNetwork.noise(AtlasNetwork.mix(seed, 11), (x + z) / 190.0);
        double patch = (AtlasNetwork.noise(AtlasNetwork.mix(seed, 12), x / 6.0 + z / 17.0)
                + AtlasNetwork.noise(AtlasNetwork.mix(seed, 13), z / 6.0 - x / 17.0)) / 2;
        double gone = wear * (1 + 0.8 * stretch);
        return AtlasNetwork.unit(AtlasNetwork.mix(seed, ((long) x << 32) ^ (z & 0xffffffffL))) * 0.6 + (patch + 1) * 0.2 < gone;
    }
}
