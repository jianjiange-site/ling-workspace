package com.dating.match.constant;

/**
 * like_record.source / visit_record.source 取值（SMALLINT）。
 * like: 1=SWIPE_RIGHT 2=DH_PLAN_ONLINE 3=DH_PLAN_OFFLINE
 * visit: 1=PROFILE_VIEW 2=DH_PLAN_ONLINE 3=DH_PLAN_OFFLINE
 */
public final class InteractionSource {

    public static final int SWIPE_RIGHT     = 1;
    public static final int PROFILE_VIEW    = 1;
    public static final int DH_PLAN_ONLINE  = 2;
    public static final int DH_PLAN_OFFLINE = 3;

    private InteractionSource() {
    }
}
