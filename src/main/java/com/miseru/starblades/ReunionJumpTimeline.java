package com.miseru.starblades;

/** Shared constants copied from Callisto 0.3.12's TIBIA_JUMP_SLAM timeline. */
public final class ReunionJumpTimeline {
    private ReunionJumpTimeline() {}

    public static final int ACTION_TICKS = 48;
    public static final int TARGET_TRACK_TICKS = 9;
    public static final int DESCENT_TICK = 9;
    public static final int LANDING_TICK = 10;
    public static final int ECHO_END = LANDING_TICK+4;
    public static final int LANDING_FAILSAFE_TICK = 30;

    public static final double TARGET_RANGE = 14.0;
    public static final double TARGET_FORWARD_DOT = .18;
    public static final double TARGET_SCORE_DISTANCE_WEIGHT = 1.45;
    public static final double TARGET_TRACK_CURRENT = .45;
    public static final double TARGET_TRACK_NEW = .55;

    public static final double LAUNCH_HORIZONTAL = .95;
    public static final double LAUNCH_VERTICAL = .84;
    public static final double VELOCITY_CURRENT = .35;
    public static final double VELOCITY_FORWARD = .65;
    public static final double DIVE_HORIZONTAL = .62;
    public static final double DIVE_VERTICAL = -.98;

    public static final double SLAM_RADIUS = 7.15;
    public static final double SLAM_Y_BELOW = 2.8;
    public static final double SLAM_Y_ABOVE = 4.2;
    public static final double TARGET_BOX_XZ_EXPANSION = .42;
    public static final double TARGET_BOX_Y_EXPANSION = .28;
    public static final double SLAM_BACKWARD_DOT_LIMIT = -.12;
    public static final double KNOCKBACK_HORIZONTAL = .96;
    public static final double KNOCKBACK_VERTICAL = .55;

    public static final double ECHO_ARC_HEIGHT = 4.2;
    public static final double ECHO_TRAVEL_TICKS = 10.0;
}
