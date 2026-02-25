# DPI Engine - Deep Packet Inspection System (Java Version)

This document explains **everything** about this project - from basic networking concepts to the complete code architecture. After reading this, you should understand exactly how packets flow through the system without needing to read the code.

---

## Table of Contents

1. [What is DPI?](#1-what-is-dpi)
2. [Networking Background](#2-networking-background)
3. [Project Overview](#3-project-overview)
4. [File Structure](#4-file-structure)
5. [The Journey of a Packet (Simple Version)](#5-the-journey-of-a-packet-simple-version)
6. [The Journey of a Packet (Multi-threaded Version)](#6-the-journey-of-a-packet-multi-threaded-version)
7. [Deep Dive: Each Component](#7-deep-dive-each-component)
8. [How SNI Extraction Works](#8-how-sni-extraction-works)
9. [How Blocking Works](#9-how-blocking-works)
10. [Building and Running](#10-building-and-running)
11. [Understanding the Output](#11-understanding-the-output)
12. [Extending the Project](#12-extending-the-project)

---

## 1. What is DPI?

**Deep Packet Inspection (DPI)** is a technology used to examine the contents of network packets as they pass through a checkpoint. Unlike simple firewalls that only look at packet headers (source/destination IP), DPI looks *inside* the packet payload.

### Real-World Uses:
- **ISPs**: Throttle or block certain applications (e.g., BitTorrent)
- **Enterprises**: Block social media on office networks
- **Parental Controls**: Block inappropriate websites
- **Security**: Detect malware or intrusion attempts

### What Our DPI Engine Does:
```
User Traffic (PCAP) → [DPI Engine] → Filtered Traffic (PCAP)
                           ↓
                    - Identifies apps (YouTube, Facebook, etc.)
                    - Blocks based on rules
                    - Generates reports
```

---

## 2. Networking Background

### The Network Stack (Layers)

When you visit a website, data travels through multiple "layers":

```
┌─────────────────────────────────────────────────────────┐
│ Layer 7: Application    │ HTTP, TLS, DNS               │
├─────────────────────────────────────────────────────────┤
│ Layer 4: Transport      │ TCP (reliable), UDP (fast)   │
├─────────────────────────────────────────────────────────┤
│ Layer 3: Network        │ IP addresses (routing)       │
├─────────────────────────────────────────────────────────┤
│ Layer 2: Data Link      │ MAC addresses (local network)│
└─────────────────────────────────────────────────────────┘
```

### A Packet's Structure

Every network packet is like a **Russian nesting doll** - headers wrapped inside headers:

```
┌──────────────────────────────────────────────────────────────────┐
│ Ethernet Header (14 bytes)                                       │
│ ┌──────────────────────────────────────────────────────────────┐ │
│ │ IP Header (20 bytes)                                         │ │
│ │ ┌──────────────────────────────────────────────────────────┐ │ │
│ │ │ TCP Header (20 bytes)                                    │ │ │
│ │ │ ┌──────────────────────────────────────────────────────┐ │ │ │
│ │ │ │ Payload (Application Data)                           │ │ │ │
│ │ │ │ e.g., TLS Client Hello with SNI                      │ │ │ │
│ │ │ └──────────────────────────────────────────────────────┘ │ │ │
│ │ └──────────────────────────────────────────────────────────┘ │ │
│ └──────────────────────────────────────────────────────────────┘ │
└──────────────────────────────────────────────────────────────────┘
```

### The Five-Tuple

A **connection** (or "flow") is uniquely identified by 5 values:

| Field | Example | Purpose |
|-------|---------|---------|
| Source IP | 192.168.1.100 | Who is sending |
| Destination IP | 172.217.14.206 | Where it's going |
| Source Port | 54321 | Sender's application identifier |
| Destination Port | 443 | Service being accessed (443 = HTTPS) |
| Protocol | TCP (6) | TCP or UDP |

**Why is this important?** 
- All packets with the same 5-tuple belong to the same connection
- If we block one packet of a connection, we should block all of them
- This is how we "track" conversations between computers

### What is SNI?

**Server Name Indication (SNI)** is part of the TLS/HTTPS handshake. When you visit `https://www.youtube.com`:

1. Your browser sends a "Client Hello" message
2. This message includes the domain name in **plaintext** (not encrypted yet!)
3. The server uses this to know which certificate to send

```
TLS Client Hello:
├── Version: TLS 1.2
├── Random: [32 bytes]
├── Cipher Suites: [list]
└── Extensions:
    └── SNI Extension:
        └── Server Name: "www.youtube.com"  ← We extract THIS!
```

**This is the key to DPI**: Even though HTTPS is encrypted, the domain name is visible in the first packet!

---

## 3. Project Overview

### What This Project Does

```
┌─────────────┐     ┌─────────────┐     ┌─────────────┐
│ Wireshark   │     │ DPI Engine  │     │ Output      │
│ Capture     │ ──► │             │ ──► │ PCAP        │
│ (input.pcap)│     │ - Parse     │     │ (filtered)  │
└─────────────┘     │ - Classify  │     └─────────────┘
                    │ - Block     │
                    │ - Report    │
                    └─────────────┘
```

### Two Versions

| Version | File | Use Case |
|---------|------|----------|
| Simple (Single-threaded) | `SimplePacketAnalyzer.java` | Learning, small captures |
| Multi-threaded | `DPIEngine.java` | Production, large captures |

---

## 4. File Structure

```
dpi-engine-java/
├── src/main/java/com/dpi/
│   ├── core/
│   │   ├── PcapReader.java             # PCAP file reading
│   │   ├── PacketParser.java           # Network protocol parsing
│   │   ├── SNIExtractor.java           # TLS/HTTP inspection
│   │   └── RuleManager.java            # Blocking rules
│   │
│   ├── models/
│   │   ├── FiveTuple.java              # Flow identifier (5 values)
│   │   ├── AppType.java                # Application types enum
│   │   ├── RawPacket.java              # Raw packet data
│   │   ├── ParsedPacket.java           # Parsed packet info
│   │   ├── Flow.java                   # Connection state
│   │   ├── Packet.java                 # Complete packet object
│   │   └── Statistics.java             # Statistics tracking
│   │
│   ├── threading/
│   │   ├── TSQueue.java                # Thread-safe queue
│   │   ├── LoadBalancer.java           # LB thread (multi-threaded)
│   │   ├── FastPath.java               # FP thread (multi-threaded)
│   │   └── OutputWriter.java           # Output thread
│   │
│   ├── simple/
│   │   └── SimplePacketAnalyzer.java   # ★ SIMPLE VERSION ★
│   │
│   └── DPIEngine.java                  # ★ MULTI-THREADED VERSION ★
│
├── src/main/resources/
│   └── rules.config                    # Blocking rules config
│
├── pom.xml                             # Maven configuration
├── generate_test_pcap.py               # Creates test data
├── test_dpi.pcap                       # Sample capture
└── README.md                           # This file
```

---

## 5. The Journey of a Packet (Simple Version)

Let's trace a single packet through `SimplePacketAnalyzer.java`:

### Step 1: Read PCAP File

```java
PcapReader reader = new PcapReader();
reader.open("capture.pcap");
```

**What happens:**
1. Open the file in binary mode (FileInputStream)
2. Read the 24-byte global header (magic number, version, etc.)
3. Verify it's a valid PCAP file

**PCAP File Format:**
```
┌────────────────────────────┐
│ Global Header (24 bytes)   │  ← Read once at start
├────────────────────────────┤
│ Packet Header (16 bytes)   │  ← Timestamp, length
│ Packet Data (variable)     │  ← Actual network bytes
├────────────────────────────┤
│ Packet Header (16 bytes)   │
│ Packet Data (variable)     │
├────────────────────────────┤
│ ... more packets ...       │
└────────────────────────────┘
```

### Step 2: Read Each Packet

```java
RawPacket raw;
while ((raw = reader.readNextPacket()) != null) {
    // raw.data contains the packet bytes
    // raw.header contains timestamp and length
}
```

**What happens:**
1. Read 16-byte packet header
2. Read N bytes of packet data (N = header.incrLen)
3. Return null when no more packets

### Step 3: Parse Protocol Headers

```java
ParsedPacket parsed = PacketParser.parse(raw);
```

**What happens (in PacketParser.java):**

```
raw.data bytes:
[0-13]   Ethernet Header
[14-33]  IP Header  
[34-53]  TCP Header
[54+]    Payload

After parsing:
parsed.srcMac  = "00:11:22:33:44:55"
parsed.destMac = "aa:bb:cc:dd:ee:ff"
parsed.srcIp   = "192.168.1.100"
parsed.destIp  = "172.217.14.206"
parsed.srcPort = 54321
parsed.destPort = 443
parsed.protocol = 6 (TCP)
parsed.hasTcp  = true
```

**Parsing the Ethernet Header (14 bytes):**
```
Bytes 0-5:   Destination MAC
Bytes 6-11:  Source MAC
Bytes 12-13: EtherType (0x0800 = IPv4)
```

**Parsing the IP Header (20+ bytes):**
```
Byte 0:      Version (4 bits) + Header Length (4 bits)
Byte 8:      TTL (Time To Live)
Byte 9:      Protocol (6=TCP, 17=UDP)
Bytes 12-15: Source IP
Bytes 16-19: Destination IP
```

**Parsing the TCP Header (20+ bytes):**
```
Bytes 0-1:   Source Port
Bytes 2-3:   Destination Port
Bytes 4-7:   Sequence Number
Bytes 8-11:  Acknowledgment Number
Byte 12:     Data Offset (header length)
Byte 13:     Flags (SYN, ACK, FIN, etc.)
```

### Step 4: Create Five-Tuple and Look Up Flow

```java
FiveTuple tuple = new FiveTuple(
    parsed.srcIp,
    parsed.destIp,
    parsed.srcPort,
    parsed.destPort,
    parsed.protocol
);

Flow flow = flows.computeIfAbsent(tuple, k -> new Flow());
```

**What happens:**
- The flow map is a HashMap: `FiveTuple → Flow`
- If this 5-tuple exists, we get the existing flow
- If not, a new flow is created
- All packets with the same 5-tuple share the same flow

### Step 5: Extract SNI (Deep Packet Inspection)

```java
// For HTTPS traffic (port 443)
if (packet.tuple.destPort == 443 && packet.payloadLength > 5) {
    Optional<String> sni = SNIExtractor.extract(payload, payloadLength);
    if (sni.isPresent()) {
        flow.setSni(sni.get());                        // "www.youtube.com"
        flow.setAppType(AppTypeMapper.toAppType(sni.get())); // AppType.YOUTUBE
    }
}
```

**What happens (in SNIExtractor.java):**

1. **Check if it's a TLS Client Hello:**
   ```
   Byte 0: Content Type = 0x16 (Handshake) ✓
   Byte 5: Handshake Type = 0x01 (Client Hello) ✓
   ```

2. **Navigate to Extensions:**
   ```
   Skip: Version, Random, Session ID, Cipher Suites, Compression
   ```

3. **Find SNI Extension (type 0x0000):**
   ```
   Extension Type: 0x0000 (SNI)
   Extension Length: N
   SNI List Length: M
   SNI Type: 0x00 (hostname)
   SNI Length: L
   SNI Value: "www.youtube.com"  ← FOUND!
   ```

4. **Map SNI to App Type:**
   ```java
   // In AppTypeMapper.java
   if (sni.toLowerCase().contains("youtube")) {
       return AppType.YOUTUBE;
   }
   ```

### Step 6: Check Blocking Rules

```java
if (ruleManager.isBlocked(tuple.srcIp, flow.getAppType(), flow.getSni())) {
    flow.setBlocked(true);
}
```

**What happens:**
```java
// Check IP blacklist
if (blockedIps.contains(srcIp)) return true;

// Check app blacklist
if (blockedApps.contains(appType)) return true;

// Check domain blacklist (substring match)
for (String domain : blockedDomains) {
    if (sni.toLowerCase().contains(domain)) return true;
}

return false;
```

### Step 7: Forward or Drop

```java
if (flow.isBlocked()) {
    dropped++;
    // Don't write to output
} else {
    forwarded++;
    // Write packet to output file
    output.writePacketHeader(packet.header);
    output.writePacketData(packet.data);
}
```

### Step 8: Generate Report

After processing all packets:
```java
// Count apps
Map<AppType, Integer> appStats = new HashMap<>();
for (Flow flow : flows.values()) {
    appStats.merge(flow.getAppType(), 1, Integer::sum);
}

// Print report
System.out.println("YouTube: 150 packets (15%)");
System.out.println("Facebook: 80 packets (8%)");
```

---

## 6. The Journey of a Packet (Multi-threaded Version)

The multi-threaded version (`DPIEngine.java`) adds **parallelism** for high performance:

### Architecture Overview

```
                    ┌─────────────────┐
                    │  Reader Thread  │
                    │  (reads PCAP)   │
                    └────────┬────────┘
                             │
              ┌──────────────┴──────────────┐
              │      hash(5-tuple) % 2      │
              ▼                             ▼
    ┌─────────────────┐           ┌─────────────────┐
    │  LB0 Thread     │           │  LB1 Thread     │
    │  (Load Balancer)│           │  (Load Balancer)│
    └────────┬────────┘           └────────┬────────┘
             │                             │
      ┌──────┴──────┐               ┌──────┴──────┐
      │hash % 2     │               │hash % 2     │
      ▼             ▼               ▼             ▼
┌──────────┐ ┌──────────┐   ┌──────────┐ ┌──────────┐
│FP0 Thread│ │FP1 Thread│   │FP2 Thread│ │FP3 Thread│
│(Fast Path)│ │(Fast Path)│   │(Fast Path)│ │(Fast Path)│
└─────┬────┘ └─────┬────┘   └─────┬────┘ └─────┬────┘
      │            │              │            │
      └────────────┴──────────────┴────────────┘
                          │
                          ▼
              ┌───────────────────────┐
              │   Output Queue        │
              └───────────┬───────────┘
                          │
                          ▼
              ┌───────────────────────┐
              │  Output Writer Thread │
              │  (writes to PCAP)     │
              └───────────────────────┘
```

### Why This Design?

1. **Load Balancers (LBs):** Distribute work across FPs
2. **Fast Paths (FPs):** Do the actual DPI processing
3. **Consistent Hashing:** Same 5-tuple always goes to same FP

**Why consistent hashing matters:**
```
Connection: 192.168.1.100:54321 → 142.250.185.206:443

Packet 1 (SYN):         hash → FP2
Packet 2 (SYN-ACK):     hash → FP2  (same FP!)
Packet 3 (Client Hello): hash → FP2  (same FP!)
Packet 4 (Data):        hash → FP2  (same FP!)

All packets of this connection go to FP2.
FP2 can track the flow state correctly.
```

### Detailed Flow

#### Step 1: Reader Thread

```java
// Main thread reads PCAP
RawPacket raw;
while ((raw = reader.readNextPacket()) != null) {
    Packet pkt = createPacket(raw);
    
    // Hash to select Load Balancer
    int lbIdx = Math.abs(pkt.tuple.hashCode()) % numLbs;
    
    // Push to LB's queue
    lbs.get(lbIdx).getQueue().put(pkt);
}
```

#### Step 2: Load Balancer Thread

```java
@Override
public void run() {
    while (running) {
        try {
            // Pop from my input queue
            Packet pkt = inputQueue.take();
            
            // Hash to select Fast Path
            int fpIdx = Math.abs(pkt.tuple.hashCode()) % numFps;
            
            // Push to FP's queue
            fps.get(fpIdx).getQueue().put(pkt);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            break;
        }
    }
}
```

#### Step 3: Fast Path Thread

```java
@Override
public void run() {
    while (running) {
        try {
            // Pop from my input queue
            Packet pkt = inputQueue.take();
            
            // Look up flow (each FP has its own flow table)
            Flow flow = flows.computeIfAbsent(pkt.tuple, k -> new Flow());
            
            // Classify (SNI extraction)
            classifyFlow(pkt, flow);
            
            // Check rules
            if (ruleManager.isBlocked(pkt.tuple.srcIp, 
                                     flow.getAppType(), 
                                     flow.getSni())) {
                stats.incrementDropped();
            } else {
                // Forward: push to output queue
                outputQueue.put(pkt);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            break;
        }
    }
}
```

#### Step 4: Output Writer Thread

```java
@Override
public void run() {
    while (running || !outputQueue.isEmpty()) {
        try {
            Packet pkt = outputQueue.poll(100, TimeUnit.MILLISECONDS);
            if (pkt != null) {
                // Write to output file
                output.writePacketHeader(pkt.header);
                output.writePacketData(pkt.data);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            break;
        }
    }
}
```

### Thread-Safe Queue

The magic that makes multi-threading work:

```java
public class TSQueue<T> {
    private final BlockingQueue<T> queue;
    private static final int CAPACITY = 10000;
    
    public TSQueue() {
        this.queue = new LinkedBlockingQueue<>(CAPACITY);
    }
    
    public void put(T item) throws InterruptedException {
        queue.put(item);  // Blocks if queue is full
    }
    
    public T take() throws InterruptedException {
        return queue.take();  // Blocks if queue is empty
    }
    
    public T poll(long timeout, TimeUnit unit) 
            throws InterruptedException {
        return queue.poll(timeout, unit);  // Wait with timeout
    }
    
    public int size() {
        return queue.size();
    }
    
    public boolean isEmpty() {
        return queue.isEmpty();
    }
}
```

**How it works:**
- `put()`: Producer adds item, signals waiting consumers
- `take()`: Consumer waits until item available, then takes it
- `poll()`: Consumer waits with timeout
- Built-in synchronization: Only one thread can access at a time
- Efficient waiting: No busy-loop, uses condition variables

---

## 7. Deep Dive: Each Component

### PcapReader.java

**Purpose:** Read network captures saved by Wireshark

**Key structures:**
```java
public class PcapGlobalHeader {
    public static final int MAGIC_NUMBER = 0xa1b2c3d4;
    
    public int magicNumber;      // Identifies PCAP format
    public int versionMajor;     // Usually 2
    public int versionMinor;     // Usually 4
    public int snaplen;          // Max packet size captured
    public int network;          // 1 = Ethernet
}

public class PcapPacketHeader {
    public int tsSec;            // Timestamp (seconds)
    public int tsUsec;           // Timestamp (microseconds)
    public int inclLen;          // Bytes saved in file
    public int origLen;          // Original packet size
}
```

**Key methods:**
- `open(filename)`: Open PCAP, validate header
- `readNextPacket()`: Read next packet into buffer (returns RawPacket or null)
- `close()`: Clean up

### PacketParser.java

**Purpose:** Extract protocol fields from raw bytes

**Key method:**
```java
public static ParsedPacket parse(RawPacket raw) {
    ParsedPacket parsed = new ParsedPacket();
    parseEthernet(raw, parsed);   // Extract MACs, EtherType
    parseIPv4(raw, parsed);       // Extract IPs, protocol, TTL
    if (parsed.protocol == 6) {
        parseTCP(raw, parsed);    // Extract ports, flags, seq numbers
    } else if (parsed.protocol == 17) {
        parseUDP(raw, parsed);    // Extract UDP ports
    }
    return parsed;
}
```

**Important concepts:**

*Network Byte Order:* Network protocols use big-endian (most significant byte first). Java handles this with `ByteBuffer`:

```java
// Helper method to read big-endian values
private static int readInt16BE(byte[] data, int offset) {
    return ((data[offset] & 0xFF) << 8) | (data[offset + 1] & 0xFF);
}

private static long readInt32BE(byte[] data, int offset) {
    return ((long)(data[offset] & 0xFF) << 24)
         | ((long)(data[offset + 1] & 0xFF) << 16)
         | ((long)(data[offset + 2] & 0xFF) << 8)
         | ((long)(data[offset + 3] & 0xFF));
}

// Or use ByteBuffer
ByteBuffer buffer = ByteBuffer.wrap(data);
buffer.order(ByteOrder.BIG_ENDIAN);
int value = buffer.getInt(offset);
```

### SNIExtractor.java

**Purpose:** Extract domain names from TLS and HTTP

**For TLS (HTTPS):**
```java
public static Optional<String> extract(byte[] payload, int length) {
    // 1. Verify TLS record header
    // 2. Verify Client Hello handshake
    // 3. Skip to extensions
    // 4. Find SNI extension (type 0x0000)
    // 5. Extract hostname string
    
    if (length < 6) return Optional.empty();
    if (payload[0] != 0x16) return Optional.empty();  // Not TLS
    if (payload[5] != 0x01) return Optional.empty();  // Not Client Hello
    
    // ... parsing logic ...
    
    return Optional.of(sniValue);
}
```

**For HTTP:**
```java
public static Optional<String> extractHttpHost(byte[] payload, int length) {
    // 1. Verify HTTP request (GET, POST, etc.)
    // 2. Search for "Host: " header
    // 3. Extract value until newline
    
    String data = new String(payload, StandardCharsets.UTF_8);
    Pattern pattern = Pattern.compile("Host:\\s*([^\\r\\n]+)");
    Matcher matcher = pattern.matcher(data);
    
    if (matcher.find()) {
        return Optional.of(matcher.group(1).trim());
    }
    return Optional.empty();
}
```

### Models

**FiveTuple.java:**
```java
public class FiveTuple {
    public final String srcIp;
    public final String destIp;
    public final int srcPort;
    public final int destPort;
    public final int protocol;
    
    @Override
    public boolean equals(Object o) {
        // Compare all 5 fields
    }
    
    @Override
    public int hashCode() {
        // Hash all 5 fields for HashMap
    }
}
```

**AppType.java:**
```java
public enum AppType {
    UNKNOWN,
    HTTP,
    HTTPS,
    DNS,
    GOOGLE,
    YOUTUBE,
    FACEBOOK,
    TIKTOK,
    TWITTER,
    GITHUB,
    // ... more apps
}
```

**Flow.java:**
```java
public class Flow {
    private String sni;
    private AppType appType;
    private boolean blocked;
    private int packetCount;
    private long byteCount;
    
    // getters and setters
}
```

---

## 8. How SNI Extraction Works

### The TLS Handshake

When you visit `https://www.youtube.com`:

```
┌──────────┐                              ┌──────────┐
│  Browser │                              │  Server  │
└────┬─────┘                              └────┬─────┘
     │                                         │
     │ ──── Client Hello ─────────────────────►│
     │      (includes SNI: www.youtube.com)    │
     │                                         │
     │ ◄─── Server Hello ───────────────────── │
     │      (includes certificate)             │
     │                                         │
     │ ──── Key Exchange ─────────────────────►│
     │                                         │
     │ ◄═══ Encrypted Data ══════════════════► │
     │      (from here on, everything is       │
     │       encrypted - we can't see it)      │
```

**We can only extract SNI from the Client Hello!**

### TLS Client Hello Structure

```
Byte 0:     Content Type = 0x16 (Handshake)
Bytes 1-2:  Version = 0x0301 (TLS 1.0)
Bytes 3-4:  Record Length

-- Handshake Layer --
Byte 5:     Handshake Type = 0x01 (Client Hello)
Bytes 6-8:  Handshake Length

-- Client Hello Body --
Bytes 9-10:  Client Version
Bytes 11-42: Random (32 bytes)
Byte 43:     Session ID Length (N)
Bytes 44 to 44+N: Session ID
... Cipher Suites ...
... Compression Methods ...

-- Extensions --
Bytes X-X+1: Extensions Length
For each extension:
    Bytes: Extension Type (2)
    Bytes: Extension Length (2)
    Bytes: Extension Data

-- SNI Extension (Type 0x0000) --
Extension Type: 0x0000
Extension Length: L
  SNI List Length: M
  SNI Type: 0x00 (hostname)
  SNI Length: K
  SNI Value: "www.youtube.com" ← THE GOAL!
```

### Our Extraction Code (Simplified)

```java
public static Optional<String> extract(byte[] payload, int length) {
    // Check TLS record header
    if (payload[0] != 0x16) return Optional.empty();  // Not handshake
    if (payload[5] != 0x01) return Optional.empty();  // Not Client Hello
    
    int offset = 43;  // Skip to session ID
    
    // Skip Session ID
    int sessionLen = payload[offset] & 0xFF;
    offset += 1 + sessionLen;
    
    // Skip Cipher Suites
    int cipherLen = readInt16BE(payload, offset);
    offset += 2 + cipherLen;
    
    // Skip Compression Methods
    int compLen = payload[offset] & 0xFF;
    offset += 1 + compLen;
    
    // Read Extensions Length
    int extLen = readInt16BE(payload, offset);
    offset += 2;
    
    // Search for SNI extension
    int extEnd = offset + extLen;
    while (offset + 4 <= extEnd) {
        int extType = readInt16BE(payload, offset);
        int extDataLen = readInt16BE(payload, offset + 2);
        offset += 4;
        
        if (extType == 0x0000) {  // SNI!
            // Parse SNI structure
            int sniLen = readInt16BE(payload, offset + 3);
            String sni = new String(
                payload, 
                offset + 5, 
                sniLen, 
                StandardCharsets.UTF_8
            );
            return Optional.of(sni);
        }
        
        offset += extDataLen;
    }
    
    return Optional.empty();  // SNI not found
}
```

---

## 9. How Blocking Works

### Rule Types

| Rule Type | Example | What it Blocks |
|-----------|---------|----------------|
| IP | `192.168.1.50` | All traffic from this source |
| App | `YOUTUBE` | All YouTube connections |
| Domain | `tiktok` | Any SNI containing "tiktok" |

### The Blocking Flow

```
Packet arrives
      │
      ▼
┌─────────────────────────────────┐
│ Is source IP in blocked list?  │──Yes──► DROP
└───────────────┬─────────────────┘
                │No
                ▼
┌─────────────────────────────────┐
│ Is app type in blocked list?   │──Yes──► DROP
└───────────────┬─────────────────┘
                │No
                ▼
┌─────────────────────────────────┐
│ Does SNI match blocked domain? │──Yes──► DROP
└───────────────┬─────────────────┘
                │No
                ▼
            FORWARD
```

### Flow-Based Blocking

**Important:** We block at the *flow* level, not packet level.

```
Connection to YouTube:
  Packet 1 (SYN)           → No SNI yet, FORWARD
  Packet 2 (SYN-ACK)       → No SNI yet, FORWARD  
  Packet 3 (ACK)           → No SNI yet, FORWARD
  Packet 4 (Client Hello)  → SNI: www.youtube.com
                           → App: YOUTUBE (blocked!)
                           → Mark flow as BLOCKED
                           → DROP this packet
  Packet 5 (Data)          → Flow is BLOCKED → DROP
  Packet 6 (Data)          → Flow is BLOCKED → DROP
  ...all subsequent packets → DROP
```

**Why this approach?**
- We can't identify the app until we see the Client Hello
- Once identified, we block all future packets of that flow
- The connection will fail/timeout on the client

---

## 10. Building and Running

### Prerequisites

- **Java 11 or higher**
- **Maven** (for dependency management and compilation)
- No external libraries needed!

### Build with Maven

**Create pom.xml:**
```xml
<?xml version="1.0" encoding="UTF-8"?>
<project>
    <modelVersion>4.0.0</modelVersion>
    <groupId>com.dpi</groupId>
    <artifactId>dpi-engine</artifactId>
    <version>2.0</version>
    
    <properties>
        <maven.compiler.source>11</maven.compiler.source>
        <maven.compiler.target>11</maven.compiler.target>
    </properties>
    
    <dependencies>
        <!-- No external dependencies needed -->
    </dependencies>
</project>
```

**Build commands:**
```bash
# Compile
mvn clean compile

# Simple version
mvn exec:java -Dexec.mainClass="com.dpi.simple.SimplePacketAnalyzer" \
              -Dexec.args="test_dpi.pcap output.pcap"

# Multi-threaded version
mvn exec:java -Dexec.mainClass="com.dpi.DPIEngine" \
              -Dexec.args="test_dpi.pcap output.pcap"

# Create JAR
mvn package
java -jar target/dpi-engine-2.0.jar test_dpi.pcap output.pcap
```

### Running

**Basic usage:**
```bash
java -jar dpi-engine.jar input.pcap output.pcap
```

**With blocking:**
```bash
java -jar dpi-engine.jar input.pcap output.pcap \
    --block-app YOUTUBE \
    --block-app TIKTOK \
    --block-ip 192.168.1.50 \
    --block-domain facebook
```

**Configure threads (multi-threaded only):**
```bash
java -jar dpi-engine.jar input.pcap output.pcap --lbs 4 --fps 4
# Creates 4 LB threads × 4 FP threads = 16 processing threads
```

### Creating Test Data

```bash
python3 generate_test_pcap.py
# Creates test_dpi.pcap with sample traffic
```

---

## 11. Understanding the Output

### Sample Output

```
╔══════════════════════════════════════════════════════════════╗
║              DPI ENGINE v2.0 (Multi-threaded)                 ║
╠══════════════════════════════════════════════════════════════╣
║ Load Balancers:  2    FPs per LB:  2    Total FPs:  4        ║
╚══════════════════════════════════════════════════════════════╝

[Rules] Blocked app: YOUTUBE
[Rules] Blocked IP: 192.168.1.50

[Reader] Processing packets...
[Reader] Done reading 77 packets

╔══════════════════════════════════════════════════════════════╗
║                      PROCESSING REPORT                        ║
╠══════════════════════════════════════════════════════════════╣
║ Total Packets:                77                              ║
║ Total Bytes:                5738                              ║
║ TCP Packets:                  73                              ║
║ UDP Packets:                   4                              ║
╠══════════════════════════════════════════════════════════════╣
║ Forwarded:                    69                              ║
║ Dropped:                       8                              ║
╠══════════════════════════════════════════════════════════════╣
║ THREAD STATISTICS                                             ║
║   LB0 dispatched:             53                              ║
║   LB1 dispatched:             24                              ║
║   FP0 processed:              53                              ║
║   FP1 processed:               0                              ║
║   FP2 processed:               0                              ║
║   FP3 processed:              24                              ║
╠══════════════════════════════════════════════════════════════╣
║                   APPLICATION BREAKDOWN                       ║
╠══════════════════════════════════════════════════════════════╣
║ HTTPS                39  50.6% ##########                     ║
║ UNKNOWN              16  20.8% ####                           ║
║ YOUTUBE               4   5.2% # (BLOCKED)                    ║
║ DNS                   4   5.2% #                              ║
║ FACEBOOK              3   3.9%                                ║
║ ...                                                           ║
╚══════════════════════════════════════════════════════════════╝

[Detected Domains/SNIs]
  - www.youtube.com -> YOUTUBE
  - www.facebook.com -> FACEBOOK
  - www.google.com -> GOOGLE
  - github.com -> GITHUB
  ...
```

### What Each Section Means

| Section | Meaning |
|---------|---------|
| Configuration | Number of threads created |
| Rules | Which blocking rules are active |
| Total Packets | Packets read from input file |
| Forwarded | Packets written to output file |
| Dropped | Packets blocked (not written) |
| Thread Statistics | Work distribution across threads |
| Application Breakdown | Traffic classification results |
| Detected SNIs | Actual domain names found |

---

## 12. Extending the Project

### Ideas for Improvement

1. **Add More App Signatures**
   ```java
   // In AppTypeMapper.java
   if (sni.toLowerCase().contains("twitch")) {
       return AppType.TWITCH;
   }
   ```

2. **Add Bandwidth Throttling**
   ```java
   // Instead of DROP, delay packets
   if (shouldThrottle(flow)) {
       Thread.sleep(10);  // 10ms delay
   }
   ```

3. **Add Live Statistics Dashboard**
   ```java
   // Separate thread printing stats every second
   new Thread(() -> {
       while (running) {
           printStats();
           Thread.sleep(1000);
       }
   }).start();
   ```

4. **Add QUIC/HTTP3 Support**
   - QUIC uses UDP on port 443
   - SNI is in the Initial packet (encrypted differently)

5. **Add Persistent Rules**
   - Save rules to configuration file
   - Load on startup

6. **Add Persistent Connection Tracking**
   ```java
   // Save flow states to database across runs
   try (Connection conn = DriverManager.getConnection("jdbc:h2:flows")) {
       Statement stmt = conn.createStatement();
       stmt.execute("INSERT INTO flows (tuple, sni, app_type) ...");
   }
   ```

---

## Summary

This Java DPI engine demonstrates:

1. **Network Protocol Parsing** - Understanding packet structure
2. **Deep Packet Inspection** - Looking inside encrypted connections
3. **Flow Tracking** - Managing stateful connections
4. **Multi-threaded Architecture** - Scaling with thread pools
5. **Producer-Consumer Pattern** - Thread-safe queues

The key insight is that even HTTPS traffic leaks the destination domain in the TLS handshake, allowing network operators to identify and control application usage.

---

## Java-Specific Implementation Notes

### Collections vs C++ STL
- `std::vector` → `ArrayList<>`
- `std::map` → `HashMap<>` or `TreeMap<>`
- `std::unordered_set` → `HashSet<>`
- `std::queue` → `BlockingQueue<>` (thread-safe)

### Threading in Java
- `std::thread` → `Thread` class or `ExecutorService`
- `std::mutex` → `synchronized`, `ReentrantLock`, or `Object.wait()/notify()`
- `std::condition_variable` → `Object.wait()/notify()` or `Condition`

### I/O in Java
- `std::ifstream` → `FileInputStream` / `FileReader`
- `std::ofstream` → `FileOutputStream` / `FileWriter`
- Memory management is automatic (garbage collection)

### Type Conversions in Java
- Use `ByteBuffer` for network byte order conversions
- Use `Integer.rotateLeft()` / `Integer.rotateRight()` for bit operations
- Byte arrays can be read with direct indexing: `byte[offset] & 0xFF`

---

## Questions?

If you have questions about any part of this Java project, the code should be well-commented and follow the same flow described in this document. Start with the simple version (`SimplePacketAnalyzer.java`) to understand the concepts, then move to the multi-threaded version (`DPIEngine.java`) to see how parallelism is added.

