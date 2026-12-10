# ==============================================================================
# DarkAppTools R8 Full Mode 最適化ルール
# ==============================================================================

# 積極的なインライン化・アクセス最適化・内部パッケージ集約を有効化
-optimizationpasses 5
-allowaccessmodification
# CrashGuard のスタックトレース判定が "net.ryuya_dev.darkapps" を照合するため、自パッケージ配下へ集約する
-repackageclasses 'net.ryuya_dev.darkapps.o'

# Vector (libxposed API 102) のエントリーポイントとライフサイクルメソッドを保持
-keep class net.ryuya_dev.darkapps.HookEntry {
    public <init>();
    public void onModuleLoaded(io.github.libxposed.api.XposedModuleInterface$ModuleLoadedParam);
    public void onPackageReady(io.github.libxposed.api.XposedModuleInterface$PackageReadyParam);
    public boolean onHotReloading(io.github.libxposed.api.XposedModuleInterface$HotReloadingParam);
    public void onHotReloaded(io.github.libxposed.api.XposedModuleInterface$HotReloadedParam);
}

# CrashGuard のスタックトレース判定（MODULE_MARKERS）がモジュール起因クラッシュを識別できるようクラス名のみ保持
-keepnames class net.ryuya_dev.darkapps.HostAppearance
-keepnames class net.ryuya_dev.darkapps.UgreenAppearance
-keepnames class net.ryuya_dev.darkapps.PovoAppearance
-keepnames class net.ryuya_dev.darkapps.SesameAppearance
-keepnames class net.ryuya_dev.darkapps.SesameWebAppearance
-keepnames class net.ryuya_dev.darkapps.NativeAppearance
-keepnames class net.ryuya_dev.darkapps.compat.DexSymbols

# AndroidManifest 登録コンポーネント
-keep class net.ryuya_dev.darkapps.ModuleApplication { *; }
-keep class net.ryuya_dev.darkapps.ConfigurationAccessReceiver { *; }
-keep class net.ryuya_dev.darkapps.ConfigProvider { *; }
-keep class net.ryuya_dev.darkapps.compat.DexKitProvider { *; }
-keep class io.github.libxposed.service.XposedProvider { *; }

# libxposed service の Binder / AIDL / Parcelable 境界を保持
-keep class io.github.libxposed.service.XposedServiceHelper {
    static void onBinderReceived(android.os.IBinder);
}
-keep interface io.github.libxposed.service.I* { *; }
-keep class io.github.libxposed.service.I*$* { *; }
-keep class io.github.libxposed.service.* implements android.os.Parcelable {
    public static final ** CREATOR;
}

# DexKit JNI (libdexkit.so) から参照される native メソッドを保持
-keep class org.luckypray.dexkit.** {
    native <methods>;
}

# ホストアプリ側 ClassLoader / DexKit へ文字列で渡すライブラリクラス名の R8 書き換えを防止
-keep class androidx.cardview.widget.CardView

# compileOnly 依存に対する警告抑止
-dontwarn io.github.libxposed.**
-dontwarn org.luckypray.dexkit.**
