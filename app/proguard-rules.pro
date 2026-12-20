# ProGuard / R8 rules for Syntara
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Keep Room entities & DAOs
-keep class ru.sfedu.syntara.data.local.entity.** { *; }
-keep class ru.sfedu.syntara.data.local.dao.** { *; }
-keep class ru.sfedu.syntara.data.local.SyntaraDatabase* { *; }

# Keep Kotlin coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}

# Keep home-screen AppWidgetProvider
-keep class ru.sfedu.syntara.widget.WordOfDayWidgetProvider { *; }
