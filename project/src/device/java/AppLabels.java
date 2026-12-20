import java.lang.reflect.Method;
import java.util.List;

// Read-only Android shell helper. No APK installation or Android SDK is needed to build it.
// Android classes are resolved on the device. If unavailable, the desktop keeps its pm inventory.
public final class AppLabels {
    private static String clean(Object value) {
        return value == null ? "" : value.toString().replace('\t',' ').replace('\n',' ').replace('\r',' ').trim();
    }

    public static void main(String[] args) {
        try {
            readLabels(Integer.parseInt(args[0]));
        } catch (Exception | LinkageError error) {
            Throwable cause = error.getCause() == null ? error : error.getCause();
            System.err.println(cause.getClass().getName() + ": " + cause.getMessage());
            System.exit(1);
        }
    }

    private static void readLabels(int user) throws Exception {
        Class.forName("android.os.Looper").getMethod("prepareMainLooper").invoke(null);
        Class<?> thread = Class.forName("android.app.ActivityThread");
        Object runtime = thread.getMethod("systemMain").invoke(null);
        Object context = thread.getMethod("getSystemContext").invoke(runtime);
        Object pm = Class.forName("android.content.Context").getMethod("getPackageManager").invoke(context);
        Class<?> manager = Class.forName("android.content.pm.PackageManager");
        Class<?> info = Class.forName("android.content.pm.PackageInfo");
        Class<?> app = Class.forName("android.content.pm.ApplicationInfo");
        Method label = manager.getMethod("getApplicationLabel", app);
        int getPermissions = manager.getField("GET_PERMISSIONS").getInt(null);
        int granted = info.getField("REQUESTED_PERMISSION_GRANTED").getInt(null);
        List<?> packages = (List<?>) manager.getMethod("getInstalledPackagesAsUser", int.class, int.class)
                .invoke(pm, getPermissions, user);
        for (Object item : packages) {
            Object ai = info.getField("applicationInfo").get(item);
            if (ai == null) continue;
            String name = clean(info.getField("packageName").get(item));
            String version = clean(info.getField("versionName").get(item));
            String display = "";
            try {
                display = clean(label.invoke(pm, ai));
            } catch (Exception ignored) {
                // Packages without accessible resources still have version metadata.
            }
            String[] permissions = (String[]) info.getField("requestedPermissions").get(item);
            int[] flags = (int[]) info.getField("requestedPermissionsFlags").get(item);
            StringBuilder row = new StringBuilder("LX\t").append(name).append('\t')
                    .append(version).append('\t').append(display).append("\tP");
            if (permissions != null) {
                for (int i = 0; i < permissions.length; i++) {
                    char status = flags == null || i >= flags.length ? '?' :
                            (flags[i] & granted) != 0 ? '+' : '-';
                    row.append('\t').append(status).append(clean(permissions[i]));
                }
            }
            System.out.println(row);
        }
    }
}
