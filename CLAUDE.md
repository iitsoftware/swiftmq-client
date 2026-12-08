# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

SwiftMQ Client is a Java messaging library that provides multiple messaging protocol implementations:
- JMS 1.1 client (SwiftMQ proprietary protocol)
- AMQP 1.0 client (standards-based)
- JNDI client (Federated)
- File transfer over JMS
- CLI administration client

## Rules
- Never use the `synchronized` keyword (methods or blocks). Use `java.util.concurrent.locks` (`ReentrantLock`, `ReentrantReadWriteLock`). Do not call foreign code (listeners, logging, other components) while holding a lock unless it must be held.
- Commit messages start with the Jira key, e.g. `SWIF-377: ...`. The base branch is `develop`.
- Never commit build outputs (`target/`). Run `mvn clean` after builds.
- Add a committed regression test for every fix wherever the module has a test setup.

## Build and Development Commands

Build the project:
```bash
mvn clean install
```

The build outputs a JAR file to `target/swiftmq-client-<version>.jar`.

Compile only:
```bash
mvn compile
```

Generate Javadocs:
```bash
mvn javadoc:javadoc
```

Build with release profile (includes sources, javadoc, and GPG signing):
```bash
mvn clean install -Prelease
```

**Note:** This project does not have a dedicated test suite in `src/test`. Test classes exist in `src/main/java/com/swiftmq/filetransfer/test` as example implementations.

## Project Requirements

- Java 11 (source and target compatibility)
- Maven 3.x
- Dependencies: JMS API 1.1, dom4j, JLine, brownies-collections

## Git Workflow

This project uses **git-flow**:
- `develop` - main development branch with latest changes
- `master` - official releases only
- Create feature branches using git-flow conventions
- All work should branch from and merge back to `develop`

## Architecture Overview

### Core Package Structure

**com.swiftmq.jms** - JMS 1.1 Implementation
- `v750/ConnectionImpl.java` - Main JMS connection implementation (1060 lines, central to JMS client)
- Uses SMQP (SwiftMQ Messaging Protocol) for wire protocol
- Implements connection pooling, session management, and reconnection logic
- Version 750 is the current protocol version

**com.swiftmq.amqp.v100** - AMQP 1.0 Implementation
- `client/` - High-level AMQP client API (Connection, Session, Producer, Consumer, etc.)
- `generated/` - Auto-generated AMQP protocol frames and performatives
- `messaging/` - AMQP message handling
- `transport/` - AMQP transport layer
- Fully independent AMQP 1.0 implementation for connecting to any AMQP broker

**com.swiftmq.jndi** - JNDI Implementation
- `v400/` - Current JNDI protocol version (Federated JNDI)
- `protocol/` - JNDI wire protocol

**com.swiftmq.filetransfer** - File Transfer over JMS
- `v941/` - Current version with latest features
- `v940/` - Previous version (maintained for compatibility)
- Enables unlimited file size transfers over JMS

**com.swiftmq.admin** - CLI Administration
- `cli/` - Command-line interface implementation
- `mgmt/` - Management protocol

**com.swiftmq.net.client** - Network Client Layer
- `Reconnector.java` - Abstract reconnection logic with failover support
- `Connection.java` - Low-level network connection
- Handles server lists, retry logic, and connection parameters

**com.swiftmq.tools** - Utility Libraries
- `requestreply/` - Request-reply pattern implementation with timeout handling
- `pipeline/` - Pipeline queue pattern for async processing with thread pool integration
- `collection/` - Concurrent collections (ring buffers, expandable lists, ordered sets)
- `concurrent/` - Concurrency utilities (semaphores)
- `timer/` - Timer and scheduling utilities
- `dump/` - Object serialization (Dumpable framework)

**com.swiftmq.swiftlet** - Swiftlet Interfaces
- Swiftlets are pluggable service modules used in SwiftMQ Router
- Client library includes interfaces for threadpool, timer, queue, store, etc.
- These are primarily for server-side use but client leverages some patterns

**com.swiftmq.mgmt** - Management Protocol
- Protocol definitions for remote management
- Used by CLI client to communicate with SwiftMQ Router

**com.swiftmq.ms.artemis** - Message Selector Implementation
- JMS message selector parser and evaluator
- Based on Artemis message selector implementation

### Key Architectural Patterns

**Request-Reply Pattern**
- `RequestRegistry` manages outstanding requests with timeout tracking
- `Request` and `Reply` are base classes for protocol messages
- Used throughout JMS, JNDI, and management protocols
- Handles async request/response correlation

**Pipeline Queue Pattern**
- `PipelineQueue` provides ordered async processing
- Integrates with ThreadPool for dispatching
- Uses visitor pattern (`POVisitor`) for processing pipeline objects
- Critical for connection-level message processing

**Protocol Versioning**
- Protocols are versioned (v400, v750, v940, v941, v100)
- `SMQPVersionRequest` negotiates protocol version on connect
- Allows backward compatibility and protocol evolution

**Connection Reconnection**
- `Reconnector` provides automatic failover across server lists
- `RecreatableConnection` interface allows sessions to be recreated on reconnect
- Maintains state during reconnection (unacknowledged messages, sessions, etc.)

**Dumpable Serialization**
- Custom serialization framework for wire protocols
- `Dumpable` interface with `writeContent/readContent` methods
- `DumpableFactory` for object instantiation during deserialization

### Protocol Wire Format

All protocols (JMS/SMQP, JNDI, Management, File Transfer) use:
1. Request/Reply pattern with correlation IDs
2. Dumpable serialization framework
3. Version negotiation on connection establishment
4. DataInput/DataOutput for efficient binary serialization

### Connection Lifecycle

1. Version negotiation (SMQPVersionRequest)
2. Authentication (challenge-response)
3. Connection parameters exchange
4. Session creation
5. Producer/Consumer creation
6. Keepalive mechanism (configurable interval)
7. Reconnection on failure (if enabled)

### Thread Safety

- Extensive use of concurrent collections (`ConcurrentHashMap`, `ConcurrentList`, `ConcurrentOrderedSet`)
- `ReentrantReadWriteLock` for reader-writer scenarios
- `AtomicBoolean`, `AtomicInteger`, `AtomicLong`, `AtomicReference` for state flags
- `Semaphore` for coordination (custom implementation in `com.swiftmq.tools.concurrent`)

## License Headers

All new files must include the Apache 2.0 license header:
```java
/*
 * Copyright 2019 IIT Software GmbH
 *
 * IIT Software GmbH licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License. You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 */
```

## System Properties

The codebase uses system properties for runtime configuration:
- `swiftmq.jms.keepalive.missing.threshold` - Keepalive failure threshold (default: 5)
- `swiftmq.request.timeout` - Request timeout in milliseconds (default: 60000)
- `swiftmq.reconnect.debug` - Enable reconnect debugging (default: false)

Check code for additional properties when debugging or configuring behavior.

## Version Management

Current version: 13.2.3 (see pom.xml)

Version numbers follow SwiftMQ's versioning scheme. The client version must be compatible with the SwiftMQ Router version for JMS/SMQP protocol, but AMQP 1.0 client is router-agnostic.
