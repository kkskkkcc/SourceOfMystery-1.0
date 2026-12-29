package com.sourceofmystery.entity;

/** Ticks counted from the start of the action. Positive azimuth is weapon side. */
public final class SoulStrike {
    private SoulStrike(){}
    public static final int SWEEP=24, CHAIN_SWEEP=15, PIERCE=7, QUICK=5;
    public static final double REACH=6.5, HALF_ANGLE=105, LENGTH=3.6, WIDTH=.42;
    public static boolean thrust(double ahead,double lateral,double radius){
        if(ahead<0||ahead>LENGTH+radius)return false;
        double end=Math.max(0,ahead-LENGTH);
        return end*end+lateral*lateral<=(WIDTH+radius)*(WIDTH+radius);
    }
    public static boolean sweep(int step,double ahead,double lateral,double radius){
        if(step< -3||step>3)return false;
        double distance=Math.hypot(ahead,lateral);
        if(distance>REACH+radius+1e-7)return false;
        if(distance<=radius)return step==0;
        double angle=Math.toDegrees(Math.atan2(lateral,ahead));
        double margin=Math.toDegrees(Math.asin(Math.min(1,radius/distance)))+1e-7;
        return Math.abs(angle)<=HALF_ANGLE+margin && Math.abs(angle+30*step)<=15+margin;
    }
}