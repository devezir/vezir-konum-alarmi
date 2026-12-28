# Vezir Location Alarm - ProGuard / R8 Rules
# Sifir kutuphane oldugu icin yalnizca temel enum ve Android bilesenleri korunur.

-keepclassmembers enum com.vezir.locationalarm.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
