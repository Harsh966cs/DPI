package com.dpi.models;

public class Flow {
    private String sni;
    private AppType appType;
    private boolean blocked;
    private int packetCount;
    private long byteCount;

    public Flow() {
        this.appType = AppType.UNKNOWN;
    }

    public String getSni() {
        return sni;
    }

    public void setSni(String sni) {
        this.sni = sni;
    }

    public AppType getAppType() {
        return appType;
    }

    public void setAppType(AppType appType) {
        this.appType = appType;
    }

    public boolean isBlocked() {
        return blocked;
    }

    public void setBlocked(boolean blocked) {
        this.blocked = blocked;
    }

    public int getPacketCount() {
        return packetCount;
    }

    public long getByteCount() {
        return byteCount;
    }

    public void registerPacket(int bytes) {
        this.packetCount++;
        this.byteCount += Math.max(bytes, 0);
    }
}
