# Measurement environment

The starting branch was feature/architecture-foundation at 41444edcd28b8bed9d7d8ba77e4669583d184173. The working tree was clean. The immediate parent bc1d001e3e97e34d6274af6d203c2436bb81112a is the Stage 1F.5A commit. The accepted Stage 1F.5B evidence gives 234 JVM passes per mode, 97 regular Android passes, seven opt-in skips, 21 online and 14 offline lint warnings, and zero lint errors. [Stage 1F.5B cases](../stage-1f5b/test-counts.tsv) · [Stage 1F.5B artifacts](../stage-1f5b/package-sizes.tsv)

| Item | Observed |
| --- | --- |
| Host | Windows NT 10.0.26300, Intel Core i5-11400H at 2.70 GHz, 16,889,290,752 bytes of physical memory |
| Emulator | Existing TuneScape_Stage1F4 on the isolated API 37 AVD with Emulator 37.3.10.0 build 16970787 and ADB 37.0.3 |
| Image and acceleration | Google Play x86_64 system image revision 7, API extension level 22, WHPX and gfxstream |
| Configuration | Four virtual CPUs, 2,048 MiB RAM, 1,095 × 2,190 portrait override at 480 dpi, all three system animation scales set to zero |
| Network | Default emulator latency and full link setting. Controlled audio and catalog or artwork fixtures use loopback routes from the test APK. Public catalog and stream evidence uses emulator networking and a bounded separate sample. |
| Variants | Standalone debug APK for platform startup measurement, debug plus test APK for deterministic device checks, optimized unsigned release APK and release AAB for packaging checks |
| Android inventory | The only locally installed image family was API 37. ADB initially listed no hardware. The owner-approved existing image was reused. No new SDK license was accepted and no SDK component was installed. |

Install the exact API-level system-image package and ABI listed by Android Studio SDK Manager for each missing runtime before extending the matrix. The SDK here has no standalone cmdline-tools installation. In Android Studio, use **Tools → SDK Manager → SDK Platforms → Show Package Details** to select an approved AOSP image where available. To use the command line after owner approval, install Android SDK Command-line Tools and select the package IDs from the SDK list. Use a disposable AVD for validation. A successful minSdk 24 build establishes compilation coverage. [SDK Manager](https://developer.android.com/tools/sdkmanager) · [Existing compatibility procedure](../stage-1e/android-matrix.md)
