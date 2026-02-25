package com.dpi;

import com.dpi.models.AppType;
import com.dpi.models.FiveTuple;
import com.dpi.models.Flow;
import com.dpi.models.Packet;
import com.dpi.models.ParsedPacket;

public class DpiDemo {
    public static void main(String[] args) {
        FiveTuple tuple = new FiveTuple("192.168.1.10", "172.217.1.110", 51700, 443, "TCP");

        ParsedPacket parsedPacket = new ParsedPacket();
        parsedPacket.setSrcIp(tuple.getSrcIp());
        parsedPacket.setDestIp(tuple.getDestIp());
        parsedPacket.setSrcPort(tuple.getSrcPort());
        parsedPacket.setDestPort(tuple.getDestPort());
        parsedPacket.setProtocol(tuple.getProtocol());
        parsedPacket.setHasTcp(true);

        byte[] payload = "TLS ClientHello (demo)".getBytes();
        Packet packet = new Packet(tuple, payload, payload.length, System.currentTimeMillis(), parsedPacket);

        Flow flow = new Flow();
        flow.setSni("www.youtube.com");
        flow.setAppType(AppType.YOUTUBE);
        flow.registerPacket(packet.getLength());

        System.out.println("DPI demo packet processed successfully.");
        System.out.println("Flow " + tuple.getSrcIp() + ":" + tuple.getSrcPort() + " -> "
                + tuple.getDestIp() + ":" + tuple.getDestPort());
        System.out.println("Detected app: " + flow.getAppType());
        System.out.println("SNI: " + flow.getSni());
        System.out.println("Packets seen: " + flow.getPacketCount() + ", bytes: " + flow.getByteCount());
    }
}
