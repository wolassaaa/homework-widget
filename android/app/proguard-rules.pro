# kotlinx.serialization: keep generated serializers of the core models.
-keepclassmembers class app.homeworkwidget.core.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclasseswithmembers class app.homeworkwidget.core.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class app.homeworkwidget.core.**$$serializer { *; }
