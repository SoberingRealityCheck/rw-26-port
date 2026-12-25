/* 文件职责：保存路网规划半径、算法与地形采样模式配置。 */
package net.shiroha233.roadweaver.config.sub;

import net.shiroha233.roadweaver.config.SubConfig;
import net.shiroha233.roadweaver.core.constants.RoadConstants;

/**
 * 路网规划配置。
 */
public final class PlanningConfig implements SubConfig {

    /**
     * 规划算法枚举。
     */
    public enum PlanningAlgorithm { KNN, DELAUNAY, RNG, MST, SNAP_BRANCH }

    private int initialPlanRadiusChunks = RoadConstants.DEFAULT_INITIAL_PLAN_RADIUS_CHUNKS;
    private boolean dynamicPlanEnabled = true;
    private int dynamicPlanRadiusChunks = RoadConstants.DEFAULT_DYNAMIC_PLAN_RADIUS_CHUNKS;
    private int dynamicPlanStrideChunks = RoadConstants.DEFAULT_DYNAMIC_PLAN_STRIDE_CHUNKS;
    private PlanningAlgorithm planningAlgorithm = PlanningAlgorithm.RNG;
    private TerrainSamplingMode terrainSamplingMode = TerrainSamplingMode.COARSE_CORRIDOR;

    /** Also link the atlas mod's cities and warp stations (AtlasRoads). */
    private boolean atlasRoads = false;
    private boolean roadBlend = true;
    /** Extra points [x, z] the old roads run through, such as one near spawn. */
    private int[][] atlasStops = {};
    /** Circles [x, z, radius] the old roads stay out of. */
    private int[][] atlasKeepClear = {};
    /** Share of the road surface lost to time, 0..1. */
    private double roadWear = 0;

    @Override
    public void sanitize() {
        atlasStops = rows(atlasStops, 2);
        atlasKeepClear = rows(atlasKeepClear, 3);
        roadWear = Double.isNaN(roadWear) ? 0 : Math.max(0, Math.min(0.9, roadWear));
        if (initialPlanRadiusChunks <= 0) initialPlanRadiusChunks = 64;
        initialPlanRadiusChunks = Math.min(RoadConstants.COARSE_REGION_MAX_RADIUS_CHUNKS, initialPlanRadiusChunks);
        if (dynamicPlanRadiusChunks <= 0) dynamicPlanRadiusChunks = RoadConstants.DEFAULT_DYNAMIC_PLAN_RADIUS_CHUNKS;
        dynamicPlanRadiusChunks = Math.min(RoadConstants.COARSE_REGION_MAX_RADIUS_CHUNKS, dynamicPlanRadiusChunks);
        if (dynamicPlanStrideChunks <= 0) {
            dynamicPlanStrideChunks = Math.max(RoadConstants.PLAN_TILE_MIN,
                    Math.min(RoadConstants.PLAN_TILE_MAX, Math.max(1, dynamicPlanRadiusChunks) / 2));
        }
        if (dynamicPlanStrideChunks > dynamicPlanRadiusChunks) {
            dynamicPlanStrideChunks = dynamicPlanRadiusChunks;
        }
        dynamicPlanStrideChunks = Math.min(RoadConstants.PLAN_TILE_MAX, dynamicPlanStrideChunks);
        if (planningAlgorithm == null) planningAlgorithm = PlanningAlgorithm.RNG;
        if (terrainSamplingMode == null) terrainSamplingMode = TerrainSamplingMode.COARSE_CORRIDOR;
    }

    @Override
    public PlanningConfig snapshot() {
        PlanningConfig copy = new PlanningConfig();
        copy.initialPlanRadiusChunks = this.initialPlanRadiusChunks;
        copy.dynamicPlanEnabled = this.dynamicPlanEnabled;
        copy.dynamicPlanRadiusChunks = this.dynamicPlanRadiusChunks;
        copy.dynamicPlanStrideChunks = this.dynamicPlanStrideChunks;
        copy.planningAlgorithm = this.planningAlgorithm;
        copy.terrainSamplingMode = this.terrainSamplingMode;
        copy.atlasRoads = this.atlasRoads;
        copy.roadBlend = this.roadBlend;
        copy.atlasStops = rows(this.atlasStops, 2);
        copy.atlasKeepClear = rows(this.atlasKeepClear, 3);
        copy.roadWear = this.roadWear;
        return copy;
    }

    public boolean atlasRoads() { return atlasRoads; }

    public int[][] atlasStops() { return atlasStops; }
    public int[][] atlasKeepClear() { return atlasKeepClear; }

    /** A copy without missing or short entries. */
    private static int[][] rows(int[][] in, int length) {
        if (in == null) return new int[0][];
        return java.util.Arrays.stream(in).filter(r -> r != null && r.length == length).map(int[]::clone).toArray(int[][]::new);
    }

    /** Roads lie on the ground as it is, in its own blocks, instead of being graded and paved. */
    public boolean roadBlend() { return roadBlend; }
    public double roadWear() { return roadWear; }
    public int initialPlanRadiusChunks() { return initialPlanRadiusChunks; }
    public void setInitialPlanRadiusChunks(int v) { this.initialPlanRadiusChunks = v; }
    public boolean dynamicPlanEnabled() { return dynamicPlanEnabled; }
    public void setDynamicPlanEnabled(boolean v) { this.dynamicPlanEnabled = v; }
    public int dynamicPlanRadiusChunks() { return dynamicPlanRadiusChunks; }
    public void setDynamicPlanRadiusChunks(int v) { this.dynamicPlanRadiusChunks = v; }
    public int dynamicPlanStrideChunks() { return dynamicPlanStrideChunks; }
    public void setDynamicPlanStrideChunks(int v) { this.dynamicPlanStrideChunks = v; }
    public PlanningAlgorithm planningAlgorithm() { return planningAlgorithm; }
    public void setPlanningAlgorithm(PlanningAlgorithm v) { this.planningAlgorithm = v; }
    public PlanningAlgorithm algorithm() { return planningAlgorithm; }
    public void setAlgorithm(PlanningAlgorithm v) { this.planningAlgorithm = v; }
    public TerrainSamplingMode terrainSamplingMode() { return terrainSamplingMode; }
    public void setTerrainSamplingMode(TerrainSamplingMode v) { this.terrainSamplingMode = v; }
}
