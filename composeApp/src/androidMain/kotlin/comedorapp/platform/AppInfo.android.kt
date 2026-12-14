package comedorapp.platform

actual fun versionAplicacion(): String {
    val context = AndroidContextHolder.applicationContext
    return runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: "1.0.0"
}
