package unleashed.android.launcher;

import unleashed.launcher.ReleaseUpdate;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.Build;
import java.io.File;
import java.io.IOException;

/** Android's APK parser and current signing certificates; deliberately does not accept key rotation. */
final class UpdatePackage {
    private UpdatePackage() {}

    @SuppressWarnings("deprecation")
    static PackageInfo installed(Context context) throws IOException {
        try {
            PackageInfo info = Build.VERSION.SDK_INT >= 33
                    ? context.getPackageManager().getPackageInfo(context.getPackageName(),
                            PackageManager.PackageInfoFlags.of(flags()))
                    : context.getPackageManager().getPackageInfo(context.getPackageName(), flags());
            if (info == null) throw new ReleaseUpdate.Problem("Cannot read the installed app version.");
            return info;
        } catch (PackageManager.NameNotFoundException e) {
            throw new ReleaseUpdate.Problem("Cannot read the installed app version.");
        }
    }

    @SuppressWarnings("deprecation")
    private static int flags() {
        return Build.VERSION.SDK_INT >= 28 ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES;
    }

    @SuppressWarnings("deprecation")
    static long version(PackageInfo p) {
        return Build.VERSION.SDK_INT >= 28 ? p.getLongVersionCode() : p.versionCode;
    }

    @SuppressWarnings("deprecation")
    private static byte[][] signers(PackageInfo p) {
        // Current APK signers, not the broader certificate history accepted by Android for rotations.
        Signature[] signatures = Build.VERSION.SDK_INT >= 28
                ? (p.signingInfo == null ? null : p.signingInfo.getApkContentsSigners()) : p.signatures;
        if (signatures == null) return null;
        byte[][] bytes = new byte[signatures.length][];
        for (int i = 0; i < bytes.length; i++) {
            if (signatures[i] == null) return null;
            bytes[i] = signatures[i].toByteArray();
        }
        return bytes;
    }

    @SuppressWarnings("deprecation")
    static void verify(Context context, File apk, ReleaseUpdate.Release release) throws IOException {
        PackageManager pm = context.getPackageManager();
        PackageInfo old = installed(context);
        PackageInfo candidate;
        try {
            candidate = Build.VERSION.SDK_INT >= 33
                    ? pm.getPackageArchiveInfo(apk.getAbsolutePath(), PackageManager.PackageInfoFlags.of(flags()))
                    : pm.getPackageArchiveInfo(apk.getAbsolutePath(), flags());
        } catch (RuntimeException e) {
            throw new ReleaseUpdate.Problem("Android could not read the APK.");
        }
        if (candidate == null) throw new ReleaseUpdate.Problem("Android could not read the APK.");
        ReleaseUpdate.verifyCandidate(context.getPackageName(), version(old), signers(old),
                candidate.packageName, version(candidate), signers(candidate), release);
    }
}
