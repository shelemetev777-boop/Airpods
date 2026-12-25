# AirPods Status for Android

Diagnostic Android app for scanning nearby Apple BLE advertisements (manufacturer ID 0x004C).

This initial build displays raw advertisement payloads and signal strength (RSSI). It does not yet decode battery percentages. Target device: Android phone with AirPods 5.


Build workflow: `.github/workflows/build.yml` runs on pushes to `main` and can also be started manually from the Actions tab.
