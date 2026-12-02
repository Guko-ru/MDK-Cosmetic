package com.mdk.cosmetic.progression;

public enum ArenaMode {
    MASK("mask", 30, 1, "arena_victory"),
    COMPANY("company", 30, 10, "arena_company"),
    MELEE("melee", 60, 50, "arena_melee"),
    HERALD("herald", 480, 1, "arena_herald");

    public final String key;
    public final int minutes;
    public final int opponents;
    public final String advancement;
    ArenaMode(String key,int minutes,int opponents,String advancement) {
        this.key=key;this.minutes=minutes;this.opponents=opponents;this.advancement=advancement;
    }
    int ticks(){return minutes*1200;}
    static ArenaMode fromSave(String name) {
        for(var mode:values())if(mode.key.equals(name))return mode;
        return MASK;
    }
}