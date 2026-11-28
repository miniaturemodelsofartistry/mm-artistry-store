package com.mmartistry.store

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source

fun statusLabel(ctx: Context, s: String): String = ctx.getString(
    when (s) {
        "confirmed" -> R.string.st_confirmed
        "ontheway" -> R.string.st_ontheway
        "delivered" -> R.string.st_delivered
        "cancelled" -> R.string.st_cancelled
        else -> R.string.st_new
    }
)

@SuppressLint("MissingPermission")
fun notifyOrder(ctx: Context, orderId: String, status: String) {
    if (Build.VERSION.SDK_INT >= 33 &&
        ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    ) return
    if (Build.VERSION.SDK_INT >= 26) {
        val ch = NotificationChannel("orders", ctx.getString(R.string.notif_channel), NotificationManager.IMPORTANCE_DEFAULT)
        ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
    }
    val pi = PendingIntent.getActivity(
        ctx, 0, Intent(ctx, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )
    val n = NotificationCompat.Builder(ctx, "orders")
        .setSmallIcon(android.R.drawable.ic_dialog_info)
        .setContentTitle(ctx.getString(R.string.notif_title))
        .setContentText(ctx.getString(R.string.notif_text, orderId.takeLast(5).uppercase(), statusLabel(ctx, status)))
        .setContentIntent(pi)
        .setAutoCancel(true)
        .build()
    try {
        NotificationManagerCompat.from(ctx).notify(orderId.hashCode(), n)
    } catch (e: SecurityException) {
    }
}

// Remembers each order's last known status and notifies when it changes.
fun syncOrderStatuses(ctx: Context, docs: List<DocumentSnapshot>) {
    val prefs = ctx.getSharedPreferences("order_status", 0)
    val ed = prefs.edit()
    docs.forEach { d ->
        val s = d.getString("status") ?: "new"
        val old = prefs.getString(d.id, null)
        if (old != null && old != s) notifyOrder(ctx, d.id, s)
        ed.putString(d.id, s)
    }
    ed.apply()
}

// Runs in the background about every 15 minutes (the system may delay it).
class OrderCheckWorker(ctx: Context, p: WorkerParameters) : Worker(ctx, p) {
    override fun doWork(): Result {
        val user = FirebaseAuth.getInstance().currentUser ?: return Result.success()
        return try {
            val snap = Tasks.await(
                FirebaseFirestore.getInstance().collection("orders")
                    .whereEqualTo("uid", user.uid).get(Source.SERVER)
            )
            syncOrderStatuses(applicationContext, snap.documents)
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }
}
