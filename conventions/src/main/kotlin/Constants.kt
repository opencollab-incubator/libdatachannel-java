object Constants {
    const val ARCH_DETECT_CONFIG = "archDetectConfiguration"
    const val DOWNLOAD_CONFIG = "downloadConfiguration"
    const val ANDROID_CONFIG = "androidConfiguration"
    const val ANDROID_CLASSIFIER_PREFIX = "android-"
    const val LINUX_CLASSIFIER_PREFIX = "linux-"
    const val WINDOWS_CLASSIFIER_PREFIX = "windows-"
    const val MACOS_CLASSIFIER_PREFIX = "macos-"
    const val FREEBSD_CLASSIFIER_PREFIX = "freebsd-"

    const val SNAPSHOTS_REPO = "openCollabSnapshots"
    const val RELEASES_REPO = "openCollabReleases"

    val CI = System.getenv("CI") != null
}