package com.uprisingmc.core.punishment;

import java.util.UUID;

/**
 * Represents a single punishment record (ban, tempban, or kick).
 */
public class Punishment {

    public enum Type { BAN, TEMPBAN, KICK, SS_BAN }

    private final UUID targetUuid;
    private final String targetName;
    private final String reason;
    private final String staff;
    private final long issuedAt;
    private final long expires;    // -1 = permanent
    private final Type type;
    private boolean active;

    public Punishment(UUID targetUuid, String targetName, String reason,
                      String staff, long issuedAt, long expires, Type type) {
        this.targetUuid = targetUuid;
        this.targetName = targetName;
        this.reason = reason;
        this.staff  = staff;
        this.issuedAt = issuedAt;
        this.expires  = expires;
        this.type   = type;
        this.active = true;
    }

    public boolean isExpired() {
        if (expires == -1) return false;
        return System.currentTimeMillis() > expires;
    }

    public boolean isActiveBan() {
        return active && (type == Type.BAN || type == Type.TEMPBAN || type == Type.SS_BAN) && !isExpired();
    }

    // ==================== Getters ====================

    public UUID getTargetUuid() { return targetUuid; }
    public String getTargetName() { return targetName; }
    public String getReason() { return reason; }
    public String getStaff() { return staff; }
    public long getIssuedAt() { return issuedAt; }
    public long getExpires() { return expires; }
    public Type getType() { return type; }
    public boolean isActive() { return active; }

    public void setActive(boolean active) { this.active = active; }

    @Override
    public String toString() {
        return "Punishment{" + type + ", " + targetName + ", expires=" + expires + "}";
    }
}
