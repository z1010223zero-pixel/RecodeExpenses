# RecordExpenses R8 / ProGuard 规则

# 保留源码行号，方便崩溃堆栈定位
-keepattributes SourceFile,LineNumberTable
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# 保护 Room 数据库实现类（Room 通过反射实例化 *_Impl）
-keep class * extends androidx.room.RoomDatabase
-keep class * extends androidx.room.RoomDatabase {
    public <init>();
}
-keep @androidx.room.Entity class * {
    <fields>;
    <init>(...);
}

# 保护 MPAndroidChart 动画属性反射（ObjectAnimator 反射调用 phaseX / phaseY）
-keep class com.github.mikephil.charting.animation.ChartAnimator {
    public void setPhase*(float);
    public float getPhase*();
}
-dontwarn com.github.mikephil.charting.**

# 保护 WorkManager Worker 反射构造
-keep class * extends androidx.work.Worker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# 保护系统组件反射入口（桌面小组件与通知监听服务）
-keep class * extends android.appwidget.AppWidgetProvider
-keep class * extends android.service.notification.NotificationListenerService
