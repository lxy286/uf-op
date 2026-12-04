package de.robv.android.xposed;

/** Compile-time stub of the XposedBridge API. Not packaged into the APK. */
public final class XposedHelpers {

    public static void findAndHookMethod(Class<?> clazz, String methodName, Object... parameterTypesAndCallback) { }

    public static void findAndHookMethod(String className, ClassLoader classLoader, String methodName,
            Object... parameterTypesAndCallback) { }

    public static java.lang.reflect.Field findField(Class<?> clazz, String fieldName) { return null; }

    public static Object getObjectField(Object obj, String fieldName) { return null; }

    public static Object callMethod(Object obj, String methodName, Object... args) { return null; }
}