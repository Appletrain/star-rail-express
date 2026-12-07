# Local Vendor Dependencies (`libs/`)

This directory does **not** track binary JARs in Git.

- When working inside `Appletrain` workspace, `build.gradle` resolves third-party vendor JARs automatically from `../../shared-libs/` (or `-PappletrainSharedLibs=<dir>` / `APPLETRAIN_SHARED_LIBS`).
- When building standalone outside the workspace, place the required vendor JARs (`wathe-1.3.2.jar`, `sre-lib-1.0.3.jar`, `ratatouille-1.4.3-1.21.1.jar`, `fabric-carpet-1.21-1.4.147+v240613.jar`, `exposure-fabric-1.21.1-1.9.11.jar`) here.
