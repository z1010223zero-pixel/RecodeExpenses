# RecordExpenses R8 / ProGuard 规则（阶段八构建加固）

# 保留源码行号，方便崩溃堆栈定位
-keepattributes SourceFile,LineNumberTable
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# 保护 Room 实体类、DAO 与数据库实现类
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao class * { *; }
-keep class com.example.recordexpenses.model.** { *; }
-keep class com.example.recordexpenses.dao.** { *; }
-keep class com.example.recordexpenses.database.** { *; }

# 保护 MPAndroidChart 图表组件与动画属性反射
-keep class com.github.mikephil.charting.** { *; }
-dontwarn com.github.mikephil.charting.**

# 保护 WorkManager Worker 反射构造
-keep class * extends androidx.work.Worker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# 保护桌面小组件 AppWidgetProvider 与通知监听服务
-keep class com.example.recordexpenses.widget.** { *; }
-keep class com.example.recordexpenses.notify.** { *; }
