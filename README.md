# AeroDesk

**By Always Possible** — A modular, ISO-less Windows-style desktop environment and ARM64
development workspace for rooted and unrooted Android flagships.

> **Status:** Early Milestone 1 (App shell, hardware profiler, privilege & host bridge).
> Wine/Vulkan runtime packs are scheduled for Milestone 2.

## Planned Architecture (v1)
- **AMOLED Dark + Liquid Glass UI:** Taskbar, Start Menu, floating app windows, Explorer (`Z:\`), live tray telemetry.
- **Hardware-Aware Routing:**
  - Rooted phones (`su` / KernelSU): `chroot` + Host Bridge (`su`)
  - Unrooted phones (`Shizuku`): `PRoot` + Host Bridge (`Shizuku`) + Phantom Process Killer guide
  - Snapdragon (Adreno): `Turnip` pack | MediaTek (Mali/Immortalis): `Vortek + bcn_layer` pack
  - Android 16+ Unprotected AVF phones: dormant `VirtualMachineManager` plugin slot
- **Deferred to v2:** Remote Windows Tile (RDP / Moonlight client).

## Disclaimer
AeroDesk is an independent project and is not affiliated with or endorsed by Microsoft
Corporation, Qualcomm, MediaTek, or OnePlus.

## License
AeroDesk original code is dual-licensed under **GPL-3.0-or-later** (`LICENSE`) OR a paid
**Commercial License** (`COMMERCIAL-LICENSE.md`). Third-party projects remain under their
own licenses (`THIRD_PARTY_NOTICES.md`).

## Support Development
Donations / Sponsor links (GitHub Sponsors / Buy Me a Coffee / UPI QR page) yahan release ke
baad add kiye ja sakte hain.
