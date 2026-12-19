# Changelog

All notable changes to **AeroDesk** (Powered by Always Possible) are documented in this file.

## [0.1.0-alpha.1] - Unreleased (Pre-release Testing)

### Added
- **Multi-module Android Kotlin + Jetpack Compose architecture** (`:app`, `:core-profiler`, `:privilege-bridge`, `:host-bridge`, `:backend-api`, `:runtime-manifests`) targeting Android 9+ (`minSdk 28`, `compileSdk 35`, `targetSdk 35`).
- **Capability Profiler (`:core-profiler`)**: Hardware detection for device model, Android SDK level, RAM/internal storage budgets, offscreen EGL14/GLES20 GPU renderer & family classification (`ADRENO`, `MALI_IMMORTALIS`, `XCLIPSE`, `OTHER`), `/dev/kvm`, `android.software.virtualization_framework`, `su`/Magisk/KernelSU presence, Shizuku availability, RAM-tier soft caps, driver pack IDs, and Android 12+ Phantom Process Killer advisory flags.
- **Privilege Bridge (`:privilege-bridge`)**: `PrivilegeProvider` abstraction with `RootProvider` (`su -c id` with bounded timeout), compile-safe `ShizukuProvider` fallback, `StandardProvider`, and Developer Settings unrooted fallback simulation.
- **Host Bridge Daemon (`:host-bridge`)**: App-private filesystem Unix domain socket JSON-RPC 2.0 server secured with `0700`/`0600` permissions, peer UID checks, and per-session 256-bit auth tokens (`telemetry.get`, `clipboard.get`/`set`, sandboxed `storage.list`, `process.fix_limits`, and opt-in `shell.exec` disabled by default).
- **Backend API & Milestone 1 Stubs (`:backend-api`)**: `RuntimeBackend` interface plus `WineBackend` (`chroot`/`PRoot` + Turnip/Vortek env preview), `LinuxDevBackend` (ARM64 `code-server`/toolchain slot), and dormant `AvfVmBackend` (SDK >= 36 + KVM + AVF gated). Remote Windows (`RDP`/Moonlight) remains deferred to v2.
- **Runtime Manifests (`:runtime-manifests`)**: `PackManager` JSON parser and SHA-256 verification helper with Milestone 2 placeholder `packs.json` entries.
- **AMOLED Dark + Liquid Glass Desktop UI (`:app`)**: Centered taskbar, Start menu drawer, draggable/resizable floating windows, live system tray telemetry, Device Profiler, `Z:\` File Explorer stub, Backends & Packs view, Settings & Developer Bridge controls, and About AeroDesk screen.
- **CI/CD & Versioning**: Single-source-of-truth `version.properties`, `scripts/bump_version.sh`, `scripts/ci_watch.sh`, and GitHub Actions workflow supporting debug artifacts and optional keystore-signed release APKs.
