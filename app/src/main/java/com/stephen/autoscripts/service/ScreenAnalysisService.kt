package com.stephen.autoscripts.service

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.Build
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.core.graphics.toColorInt
import com.stephen.autoscripts.R
import com.stephen.autoscripts.base.appContext
import com.stephen.autoscripts.data.ScriptType
import com.stephen.autoscripts.ui.MainActivity
import com.stephen.autoscripts.utils.ActivateManager.getActivateStatus
import com.stephen.commonhelper.utils.debugLog
import com.stephen.commonhelper.utils.errorLog
import com.stephen.commonhelper.utils.infoLog

/**
 * 由硬按键事件触发，获取屏幕上内容并进行分析，模仿OPPO小布记忆雏形
 */
@SuppressLint("AccessibilityPolicy")
class ScreenAnalysisService : AccessibilityService() {

    private lateinit var mNotification: Notification

    companion object {
        const val CHANNEL_ID = "ScreenAnalysisChannel"
        const val CHANNEL_NAME = "屏幕数据分析"
    }

    private val volumeKeyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == "android.media.VOLUME_CHANGED_ACTION") {
                val streamType = intent.getIntExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", -1)
                val streamValue = intent.getIntExtra("android.media.EXTRA_VOLUME_STREAM_VALUE", -1)
                val previousStreamValue =
                    intent.getIntExtra("android.media.EXTRA_PREV_VOLUME_STREAM_VALUE", -1)

                if (streamType == AudioManager.STREAM_MUSIC) {
                    Log.d(
                        "VolumeKeyReceiver",
                        "当前音乐音量: $streamValue, 上一次音量: $previousStreamValue"
                    )

                    if (streamValue < previousStreamValue) {
                        // 音量减小
                        Log.d("VolumeKeyReceiver", "检测到音量减小键被按下")
                        // 在这里添加你的逻辑，例如触发某些操作
                        scanAllNodeInfo()
                    }
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        // 激活状态校验
        if (getActivateStatus(ScriptType.AUTO_SKIP_ADDS.key)) {
            // 已激活
        } else {
            stopSelf()
        }

        infoLog("Device Name: ${Build.BRAND} / ${Build.MODEL}")
        startForegRround()

        // 初始化并注册广播接收器
        val filter = IntentFilter("android.media.VOLUME_CHANGED_ACTION")
        registerReceiver(volumeKeyReceiver, filter)

        debugLog("音量键监听已启动")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        debugLog("packageName: ${event.packageName}")

    }

    private fun scanAllNodeInfo() {
        infoLog("=======>scanAllNodeInfo<=====")
        val rootNode = rootInActiveWindow
        val tempStringList = mutableListOf<String?>()
        extractTextFromNode(rootNode, tempStringList)

        tempStringList.forEach {
            infoLog("itemString: $it")
        }
    }

    override fun onInterrupt() {
        errorLog("onInterrupt")
    }

    override fun onDestroy() {
        super.onDestroy()
        // 取消注册广播接收器
        unregisterReceiver(volumeKeyReceiver)
        Log.d("ScreenAnalysisService", "音量键监听已停止")
    }

    private fun startForegRround() {
        infoLog("startForegRround")

        createChannel(appContext)

        val notifyIntent = Intent(appContext, MainActivity::class.java)

        val title = "ScreenAnalysis"
        val message = "触发式屏幕数据分析前台服务"

        notifyIntent.putExtra("title", title)
        notifyIntent.putExtra("message", message)
        notifyIntent.putExtra("notification", true)

        notifyIntent.flags = Intent.FLAG_ACTIVITY_NEW_TASK

        val pendingIntent =
            PendingIntent.getActivity(appContext, 0, notifyIntent, PendingIntent.FLAG_MUTABLE)

        mNotification = Notification.Builder(appContext, CHANNEL_ID)
            // Set the intent that will fire when the user taps the notification
            .setContentIntent(pendingIntent)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setAutoCancel(true)
            .setContentTitle(title)
            .setStyle(
                Notification.BigTextStyle()
                    .bigText(message)
            )
            .setContentText(message).build()

        startForeground(999, mNotification)
    }

    private fun createChannel(context: Context) {
        val notificationManager =
            context.getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        val importance = NotificationManager.IMPORTANCE_HIGH
        val notificationChannel = NotificationChannel(CHANNEL_ID, CHANNEL_NAME, importance)
        notificationChannel.enableVibration(true)
        notificationChannel.setShowBadge(true)
        notificationChannel.enableLights(true)
        notificationChannel.lightColor = "#e8334a".toColorInt()
        notificationChannel.description = "notification channel description"
        notificationChannel.lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        notificationManager.createNotificationChannel(notificationChannel)
    }

    /**
     * 递归遍历 AccessibilityNodeInfo 树并提取文本
     * @param nodeInfo 当前节点
     * @param extractedTextList 存储提取到的字符串的列表
     */
    private fun extractTextFromNode(
        nodeInfo: AccessibilityNodeInfo?,
        extractedTextList: MutableList<String?>
    ) {
        if (nodeInfo == null) {
            return
        }
        // 1. 尝试获取节点的文本内容 (适用于 TextView, EditText 等)
        if (nodeInfo.getText() != null && nodeInfo.getText().length > 0) {
            val text = nodeInfo.getText().toString().trim { it <= ' ' }
            if (!text.isEmpty()) {
                extractedTextList.add(text)
            }
        }
        // 2. 尝试获取节点的内容描述 (适用于 ImageButton 等没有可见文本的控件)
        if ((nodeInfo.contentDescription != null) && (nodeInfo.contentDescription.length > 0)) {
            val description = nodeInfo.contentDescription.toString().trim { it <= ' ' }
            if (!description.isEmpty() &&
                (nodeInfo.getText() == null || nodeInfo.getText().length == 0)
            ) {
                // 只有当节点没有设置文本时，才添加内容描述，避免重复
                extractedTextList.add(description)
            }
        }
        // 3. 递归遍历所有子节点
        for (i in 0..<nodeInfo.childCount) {
            val child = nodeInfo.getChild(i)
            extractTextFromNode(child, extractedTextList)
        }
    }
}