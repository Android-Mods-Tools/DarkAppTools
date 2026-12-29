# Cached target discovery

Dark App Tools bundles DexKit 2.3.1 and uses separate discovery rules for povo and UgreenConnect. The module checks caller UIDs and resolves installed APK paths itself. Discovery runs locally and stores results in the module’s private storage.

## Discovery lifetime

The provider prepares installed targets on a background worker. Each cache key includes the schema (8), module version, Android SDK and build fingerprint, target package, version and update time, and the paths, lengths and modification times of the base APK and splits. An unchanged installation reuses the result without loading DexKit or opening a native bridge.

A file lock serializes attempts for each app. Before starting discovery, the provider records the attempt so an interruption cannot cause unlimited retries. After three interrupted attempts the generation stays marked as interrupted. Completed results, including unresolved bindings and failures, remain cached until the generation changes or the user resets the cache.

## Proof and compatibility boundaries

Both apps use Kotlin discovery rules on Android 15 and later. The module checks class relationships, method signatures and field access before applying app-specific changes. Ambiguous or missing bindings leave the corresponding feature disabled. Each mapping belongs to the installed APKs and their defining class loader.

For povo, a version outside the built-in list must pass the complete rendering check. UgreenConnect can apply the base theme while discovery runs in the background. Its profile and account hooks wait for the matching bindings. Hot reload preserves the existing view roots and reconnects the new hooks on the main thread.

## Rebuilding and verification

Run the repository's tests, lint, release build and license checks. Cache regression tests cover reuse, negative results, updates, concurrency, interruption, corruption and encoding. Offline tests additionally exercised real DexKit against renamed/ambiguous fixture APKs and the reviewed Android 16/17 APKs. Native arm64/x86_64 load segments use 16 KiB alignment. Tests do not establish future firmware behavior.

The external update-resilience test suite and local device evidence must remain separate from distribution. See [dependency licensing and replacement](dexkit-licensing.md).
