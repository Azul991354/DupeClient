# DupeClient

**A lightweight Java networking library for Bedrock/RakNet.**

DupeClient is an independent Java project focused on networking, connection management, RakNet framing and packet handling. Built for proxying and analyzing Bedrock traffic, with a NoPacket (fake-ACK) layer to survive lag without getting kicked.

## Features

- **RakNet:** Packet construction, ACK/NACK parsing, sequence tracking.
- **Proxy:** Bidirectional UDP relay with instance validation (server_id) and selective NoPacket.
- **Crypto:** X25519 key exchange + AES-256-CBC, SHA-256 checksum, ready for the Bedrock handshake.
- **NoPacket:** Only spoofs unconfirmed sequences (>200 ms), doesn't flood.
- **Lightweight:** Designed with simplicity and modularity in mind.
- **Java:** Written in pure Java.
- **JitPack:** Distributed through JitPack.

## Installation

Add JitPack to your repositories. In `settings.gradle`:

```gradle
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        mavenCentral()
        maven { url 'https://jitpack.io' }
    }
}
```

In `settings.gradle.kts`:

```kotlin
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
    }
}
```

Add DupeClient as a dependency:

```gradle
dependencies {
    implementation 'com.github.Azul991354:DupeClient:2.0.0'
}
```

```kotlin
dependencies {
    implementation("com.github.Azul991354:DupeClient:1.0.4")
}
```

Version badge:

```markdown
[![](https://jitpack.io/v/Azul991354/DupeClient.svg)](https://jitpack.io/#Azul991354/DupeClient)
```

## Package Structure

```
com.dupeclient
├── Crypto.java
├── Proxy.java
└── RakNet.java
```

## Usage

```java
Proxy proxy = new Proxy();
proxy.setNoPacket(true);          // selective fake-ACK
proxy.start("2b2tpe.org", 19132, 19133);
// ... the client points at 127.0.0.1:19133
proxy.stop();
```

`Proxy.isInstanceOk()` returns `false` if the received `server_id` doesn't match a known instance.

## Supported Instances

| Host | server_id | Protocol |
|------|-----------|----------|
| 2b2tpe.org (machine A) | 1917146152 | 419 (1.20.x) |
| 2b2tbe.org (machine B) | 1639273839 | 2259 |

## Requirements

- Java 8 or newer.
- For `Crypto` with X25519: JDK 11+ or Android API 33+ (or BouncyCastle/Conscrypt on older versions).
- Maven or Gradle.

## How It Works

1. The client connects to `127.0.0.1:<localPort>`.
2. The proxy opens a UDP socket to the real target and forwards the RakNet handshake.
3. On `openConnectionReply1` (0x06) the `server_id` is validated against the known instances.
4. Once NoPacket is on, unconfirmed sequences older than 200 ms get a spoofed ACK so the client doesn't retransmit into a lagging link.
5. ACKs/NACKs coming from the server are parsed so confirmed sequences are never spoofed.

## Known Limitations

- **Bedrock only.** The proxy speaks RakNet, not the Java protocol. The 25565 endpoint of the network is a fake ping responder, not a real Java world.
- **No query (GS4).** The target disables UDP query, so plugins/version aren't exposed that way.
- **No crypto in the relay yet.** `Crypto.java` is provided but the `Proxy` does not wire the encrypted section of the frame automatically. The handshake IDs (0x03/0x04) and payload encryption must be hooked in by the caller.
- **X25519 availability.** Native `X25519` needs JDK 11+ / Android API 33+. Older runtimes require BouncyCastle or Conscrypt.
- **NoPacket is heuristic.** It spoofs based on a 200 ms threshold; a very laggy link can still desync because a spoofed ACK hides a real loss.
- **Single client per proxy instance.** One ```Proxy``` object serves one local socket; multiplexing is not implemented.
- **No reconnection logic.** If the remote drops, the proxy does not re-handshake on its own.
- **Protocol pinned to RakNet.** Newer Bedrock builds moving to NetherNet are out of scope for now.

## Roadmap

- Wire `Crypto` into the relay (0x03/0x04 handling, per-packet payload encryption).
- Configurable NoPacket threshold and per-sequence retry budget.
- Multiplexing and reconnect handling.
- Unit tests for ACK/NACK parsing and sequence tracking.

## Project Status

**Version:** 1.0.4

**Status:** Early development.

More features and improvements are planned.

## License

See the LICENSE file for licensing information.

---

Developed by **Azul991354**.
