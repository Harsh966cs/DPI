package com.dpi.models;

public class Packet {
    private FiveTuple tuple;
    private byte[] data;
    private int length;
    private long timestamp;
    private ParsedPacket parsed;

    public Packet(FiveTuple tuple, byte[] data, int length, long timestamp, ParsedPacket parsed) {
        this.tuple = tuple;
        this.data = data;
        this.length = length;
        this.timestamp = timestamp;
        this.parsed = parsed;
    }

    public FiveTuple getTuple() {
        return tuple;
    }

    public void setTuple(FiveTuple tuple) {
        this.tuple = tuple;
    }

    public byte[] getData() {
        return data;
    }

    public void setData(byte[] data) {
        this.data = data;
    }

    public int getLength() {
        return length;
    }

    public void setLength(int length) {
        this.length = length;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
    }

    public ParsedPacket getParsed() {
        return parsed;
    }

    public void setParsed(ParsedPacket parsed) {
        this.parsed = parsed;
    }
}
