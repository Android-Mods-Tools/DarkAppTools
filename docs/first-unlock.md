# First-unlock startup boundary

Each APK bundles `UnlockGate` from `xposed-runtime-kit`. The local `FirstUnlockGate` keeps hook setup and lifecycle capture separate from features that need credential-encrypted storage.

`FirstUnlockGate` runs initialization synchronously when `UnlockGate.isUnlocked` reports that the user has unlocked the device. While locked, repeated lifecycle callbacks share one subscription to `ACTION_USER_UNLOCKED`. `UnlockGate` handles unlock during registration, ignores duplicate signals and removes the receiver after delivery. When a module instance retires during hot reload, `FirstUnlockGate.cancel()` cancels its pending subscription even if registration is still in progress. Locking the screen again leaves the user's storage unlocked.

Deferred callbacks run outside the Xposed protective boundary. `FirstUnlockGate` logs initialization exceptions so the host can continue running. The gate needs no polling, alarms, jobs, services or cross-app startup coordinator.

The injected host starts independently of the module's boot receiver. Waiting for unlock inside the host prevents it from trying to use the module’s provider and cache before credential-encrypted storage is available.

The `UnlockGate.run` unit tests cover immediate startup, duplicate broadcasts, unlock between the initial check and registration, synchronous delivery during registration, and late signals after cancellation.
