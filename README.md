# DPI Engine (Java)

A small Java starter project that models key DPI (Deep Packet Inspection) objects and includes a runnable demo.

## 1) Prerequisites

- Java JDK 8 or newer
- Optional: Maven 3.8+

Check your Java install:

```bash
java -version
javac -version
```

## 2) Project layout

```text
src/main/java/com/dpi/
  DpiDemo.java
  models/
    AppType.java
    FiveTuple.java
    Flow.java
    Packet.java
    ParsedPacket.java
    RawPacket.java
    Statistics.java
```

## 3) Run now (works without Maven)

From repository root:

```bash
mkdir -p out
javac -d out $(find src/main/java -name "*.java")
java -cp out com.dpi.DpiDemo
```

Expected output:

```text
DPI demo packet processed successfully.
Flow 192.168.1.10:51700 -> 172.217.1.110:443
Detected app: YOUTUBE
SNI: www.youtube.com
Packets seen: 1, bytes: 22
```

## 4) Run with Maven (if repository access is allowed)

```bash
mvn clean package
java -cp target/dpi-engine-1.0-SNAPSHOT.jar com.dpi.DpiDemo
```

If Maven fails with plugin/download errors (for example HTTP 403 from Maven Central), use section **3** instead.

## 5) What this demo does

`DpiDemo` creates:

- a `FiveTuple` to represent one network flow,
- a `ParsedPacket` metadata object,
- a `Packet` with payload bytes,
- a `Flow` classification set to `AppType.YOUTUBE`,
- and updates packet/byte counters.

This gives you a guaranteed compile/run baseline you can extend into a full parser/rule engine.

## 6) Troubleshooting

### `javac: command not found`
Install a JDK and ensure `JAVA_HOME`/`PATH` are set.

### Maven fails to resolve plugins
This is usually an environment/network policy issue. Use the plain `javac` workflow above.

### `Could not find or load main class com.dpi.DpiDemo`
Make sure you ran `javac` with `-d out` and are launching with `-cp out` from the project root.
