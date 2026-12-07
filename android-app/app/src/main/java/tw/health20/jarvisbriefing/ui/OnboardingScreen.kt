package tw.health20.jarvisbriefing.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import tw.health20.jarvisbriefing.R
import tw.health20.jarvisbriefing.alarm.AlarmScheduler
import tw.health20.jarvisbriefing.ui.theme.JarvisBg
import tw.health20.jarvisbriefing.ui.theme.JarvisBorder
import tw.health20.jarvisbriefing.ui.theme.JarvisCard
import tw.health20.jarvisbriefing.ui.theme.JarvisCyan
import tw.health20.jarvisbriefing.ui.theme.JarvisGreen
import tw.health20.jarvisbriefing.ui.theme.JarvisOrange
import tw.health20.jarvisbriefing.ui.theme.JarvisText
import tw.health20.jarvisbriefing.ui.theme.JarvisTextMuted

/**
 * 首次開啟權限與防殺背景引導頁：
 * 逐步引導使用者授權：通知、精確鬧鐘、關閉電池最佳化，並附上各品牌自啟動說明。
 */
@Composable
fun OnboardingScreen(
    alarmTimeDisplay: String,
    onFinish: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var notifGranted by remember { mutableStateOf(hasNotificationPermission(context)) }
    var exactAlarmGranted by remember { mutableStateOf(AlarmScheduler.canScheduleExact(context)) }
    var batteryIgnored by remember { mutableStateOf(isBatteryOptimizationIgnored(context)) }
    var showBrandGuides by remember { mutableStateOf(false) }

    // 從系統設定頁返回時自動刷新授權狀態
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notifGranted = hasNotificationPermission(context)
                exactAlarmGranted = AlarmScheduler.canScheduleExact(context)
                batteryIgnored = isBatteryOptimizationIgnored(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notifGranted = granted
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(JarvisBg)
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(id = R.drawable.app_logo),
                contentDescription = "健人晨報 LOGO",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(14.dp))
            )
            Spacer(Modifier.width(14.dp))
            Column {
                Text(
                    text = "J.A.R.V.I.S. 啟動引導",
                    color = JarvisCyan,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "歡迎使用《健人晨報》",
                    color = JarvisText,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Text(
            text = "為了讓每天早上 $alarmTimeDisplay 準時播報語音新聞不被手機省電功能擋住，請依序確認以下 3 項授權：",
            color = JarvisTextMuted,
            fontSize = 16.sp,
            lineHeight = 24.sp
        )

        // 1. 通知權限
        PermissionStepCard(
            stepTitle = "1. 允許顯示通知（媒體控制列）",
            description = "播報時會在鎖定畫面顯示「暫停、下一則、貪睡 10 分鐘、停止」按鈕。",
            granted = notifGranted,
            buttonLabel = if (notifGranted) "已完成授權" else "點我允許通知",
            onClick = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        )

        // 2. 精確鬧鐘權限
        PermissionStepCard(
            stepTitle = "2. 允許設定「精確鬧鐘」",
            description = "讓每天 $alarmTimeDisplay 準時喚醒手機播放語音簡報（提前 5 分鐘預載資料）。",
            granted = exactAlarmGranted,
            buttonLabel = if (exactAlarmGranted) "已開啟精確鬧鐘" else "前往開啟精確鬧鐘",
            onClick = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val intent = Intent(
                        Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                        Uri.parse("package:${context.packageName}")
                    )
                    runCatching { context.startActivity(intent) }
                }
            }
        )

        // 3. 關閉電池最佳化
        PermissionStepCard(
            stepTitle = "3. 關閉電池最佳化（不受限制）",
            description = "避免手機睡眠過深時，把清晨背景預載與語音服務強制關閉。",
            granted = batteryIgnored,
            buttonLabel = if (batteryIgnored) "已設為不受限制" else "前往關閉電池限制",
            onClick = {
                val reqIntent = Intent(
                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:${context.packageName}")
                )
                val fallbackIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                runCatching { context.startActivity(reqIntent) }
                    .onFailure { runCatching { context.startActivity(fallbackIntent) } }
            }
        )

        // 各手機品牌自啟動說明
        Card(
            colors = CardDefaults.cardColors(containerColor = JarvisCard),
            border = BorderStroke(1.dp, JarvisBorder),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "4. 各品牌「自啟動／防殺背景」教學",
                        color = JarvisText,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(onClick = { showBrandGuides = !showBrandGuides }) {
                        Text(if (showBrandGuides) "收合" else "展開查看")
                    }
                }
                if (showBrandGuides) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = BRAND_GUIDES_TEXT,
                        color = JarvisTextMuted,
                        fontSize = 15.sp,
                        lineHeight = 23.sp
                    )
                }
            }
        }

        Spacer(Modifier.height(4.dp))

        Button(
            onClick = onFinish,
            colors = ButtonDefaults.buttonColors(containerColor = JarvisCyan),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
        ) {
            Text(
                text = "完成設定，進入今日晨報",
                color = JarvisBg,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun PermissionStepCard(
    stepTitle: String,
    description: String,
    granted: Boolean,
    buttonLabel: String,
    onClick: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = JarvisCard),
        border = BorderStroke(1.dp, if (granted) JarvisGreen else JarvisBorder),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stepTitle,
                    color = JarvisText,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = if (granted) "已就緒" else "待設定",
                    color = if (granted) JarvisGreen else JarvisOrange,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(text = description, color = JarvisTextMuted, fontSize = 15.sp)
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = onClick,
                enabled = !granted,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(buttonLabel, fontSize = 16.sp)
            }
        }
    }
}

fun hasNotificationPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
}

fun isBatteryOptimizationIgnored(context: Context): Boolean {
    val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    return pm.isIgnoringBatteryOptimizations(context.packageName)
}

const val BRAND_GUIDES_TEXT = """
• 三星 (Samsung)：設定 → 應用程式 → 健人晨報 → 電池 → 選「不受限制」；另外在「裝置維護 → 電池 → 背景使用限制 → 永不休眠的應用程式」加入本 App。
• 小米 / 紅米 (MIUI / HyperOS)：設定 → 應用程式管理 → 權限 → 自啟動 → 開啟「健人晨報」；再到「省電策略」設為「無限制」。
• OPPO / Realme (ColorOS)：設定 → 應用程式 → 應用程式管理 → 健人晨報 → 電池使用情況 → 開啟「允許完全背景行為」與「允許自動啟動」。
• vivo (Funtouch)：設定 → 電池 → 背景耗電管理 → 找到「健人晨報」 → 設為「允許高耗電」；並在「i管家」開啟自啟動。
• ASUS (ZenFone)：設定 → 電池 → PowerMaster → 自啟動管理 → 開啟「健人晨報」。
• Google Pixel：設定 → 應用程式 → 健人晨報 → 應用程式電池用量 → 選「不受限制」。
"""
