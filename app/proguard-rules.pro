# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# 7-Zip-JBinding-4Android (RAR4 / RAR5 extraction via JNI & reflection)
-keep class net.sf.sevenzipjbinding.** { *; }
-keep interface net.sf.sevenzipjbinding.** { *; }
-keepclasseswithmembernames class * {
    native <methods>;
}
-keepclassmembers class * implements net.sf.sevenzipjbinding.IArchiveOpenCallback,
                                     net.sf.sevenzipjbinding.IArchiveOpenVolumeCallback,
                                     net.sf.sevenzipjbinding.IArchiveExtractCallback,
                                     net.sf.sevenzipjbinding.ICryptoGetTextPassword,
                                     net.sf.sevenzipjbinding.ISequentialInStream,
                                     net.sf.sevenzipjbinding.ISequentialOutStream,
                                     net.sf.sevenzipjbinding.IInStream,
                                     net.sf.sevenzipjbinding.IProgress {
    *;
}
