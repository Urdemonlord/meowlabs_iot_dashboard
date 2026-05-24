# 🐾 MeowLabs — IoT Telemetry & Supervisory Control Dashboard

An adaptive, production-grade native Android dashboard engineered for monitoring heterogeneous industrial IoT grids and real-time telemetry streams. **MeowLabs** pairs enterprise-level features—such as live telemetry simulation, user-configurable alarm thresholds, local SQLite persistence, and CSV exports—with a fun, delightful, feline-themed visual wrapper.

---

## 📖 Repository Description

> **MeowLabs** is an adaptive, high-performance native Android supervisory workspace and IoT console built using Jetpack Compose, Kotlin, and Room SQLite. Designed to aggregate real-time metrics across industrial rooms, zones, and custom-defined hardware node profiles, it incorporates active background simulation loops, responsive boundary threshold warnings, edge-to-edge Material 3 adaptive UI canonical layouts, state telemetry graphing, and automatic database exports.

---

## 🎯 Architecture & Technologies

MeowLabs leverages ultra-modern Android development techniques to deliver an offline-first, exceptionally responsive developer-and-operator experience:

- **Jetpack Compose + Material Design 3 (M3):** Fluid, fully reactive user interface featuring unified light/dark color schemes, standard custom margins, spacious negative space, and custom vector icons.
- **Model-View-ViewModel (MVVM):** Reactive UI states driven by stateful `ViewModel` controllers communicating via Kotlin Coroutines and asynchronous `StateFlow` pipes.
- **Local Room Database (SQLite):** Efficient relational local replication of devices, live alert history, pending downlink commands, active hardware network profiles, and historic telemetry buffers.
- **Local Background Telemetry Simulation:** A background execution daemon running inside the Repository that simulates real-time device updates (HVAC, power meters, environmental sensors) and validates updates against customizable boundary alert rules.
- **Custom Adaptive Iconry:** Beautifully branded adaptive vector artwork featuring a curious control operator cat popping up above an interactive telemetry console screen.

---

## ✨ Core Features

1. **Heterogeneous Device Dashboard Grid**
   - High-contrast card widgets grouped by **Zones** / **Rooms** to match real-world physical structures.
   - Distinct gauges, sparkline sparkplots, Numeric meters, and binary switches dynamically generated based on hardware capabilities.
   - Pin/Unpin capability for immediate priority viewing.

2. **Supersonic Local Alert & Notifications Engine**
   - User-defined boundary rules (e.g., above or below specific thresholds).
   - Real-time notification-channel broadcasts to simulated and local device taskbars when a sensor trigger is breached.
   - Full Alert History pane with individual and bulk-acknowledgment states.

3. **Multi-Protocol Connection Profiles**
   - Built-in simulation profile out-of-the-box.
   - Customizable connection sheets to hook up to MQTT clients, HTTP server backends, or custom WebSocket nodes.

4. **Telemetry Diagnostics & CSV Sharing**
   - Select granular measurement properties to visualize history.
   - Live CSV compilation of local telemetry parameters, instantly exportable to emails, messaging, or system drives via a native share sheet.

---

## 🛠️ Build and Running Instructions

This application is fully standard and requires only the default Gradle toolchain.

### Prerequisites
- Android Studio Ladybug (or higher)
- Android SDK 34 (Compile level API)
- JDK 17+

### Build App APK
```bash
gradle assembleDebug
```

### Run Unit & Instrumented Tests
To run unit and database validation tests:
```bash
gradle :app:testDebugUnitTest
```
