package com.uprisingmc.core.screenshare;

import org.bukkit.Location;

import java.util.UUID;

/**
 * Represents an active screen-share session for one player.
 */
public class ScreenShareSession {

    private final UUID suspectUuid;
    private final String suspectName;
    private final UUID staffUuid;
    private final String staffName;
    private final long startTime;
    private final Location savedLocation; // where to tp back after SS ends
    private boolean ended;
    private int durationSeconds; // current session duration cap (extendable)

    public ScreenShareSession(UUID suspectUuid, String suspectName,
                               UUID staffUuid, String staffName,
                               Location savedLocation) {
        this.suspectUuid  = suspectUuid;
        this.suspectName  = suspectName;
        this.staffUuid    = staffUuid;
        this.staffName    = staffName;
        this.savedLocation = savedLocation;
        this.startTime    = System.currentTimeMillis();
        this.ended        = false;
        this.durationSeconds = 0; // 0 = no limit
    }

    public long getElapsedSeconds() {
        return (System.currentTimeMillis() - startTime) / 1000;
    }

    public String getFormattedElapsed() {
        long secs = getElapsedSeconds();
        long m = secs / 60;
        long s = secs % 60;
        return String.format("%02d:%02d", m, s);
    }

    // ==================== Getters / Setters ====================

    public UUID getSuspectUuid() { return suspectUuid; }
    public String getSuspectName() { return suspectName; }
    public UUID getStaffUuid() { return staffUuid; }
    public String getStaffName() { return staffName; }
    public long getStartTime() { return startTime; }
    public Location getSavedLocation() { return savedLocation; }
    public boolean isEnded() { return ended; }
    public void setEnded(boolean ended) { this.ended = ended; }
    public int getDurationSeconds() { return durationSeconds; }
    public void setDurationSeconds(int secs) { this.durationSeconds = secs; }
}
