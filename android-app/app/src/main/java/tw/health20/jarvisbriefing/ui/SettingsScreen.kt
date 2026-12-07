package tw.health20.jarvisbriefing.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tw.health20.jarvisbriefing.alarm.AlarmScheduler
import tw.health20.jarvisbriefing.data.PrefsStore
import tw.health20.jarvisbriefing.ui.theme.JarvisBg
import tw.health20.jarvisbriefing.ui.theme.JarvisBorder
import tw.health20.jarvisbriefing.ui.theme.JarvisCard
import tw.health20.jarvisbriefing.ui.theme.JarvisCyan
import tw.health20.jarvisbriefing.ui.theme.JarvisCyanDim
import tw.health20.jarvisbriefing.ui.theme.JarvisGreen
import tw.health20.jarvisbriefing.ui.theme.JarvisText
import tw.health20.jarvisbriefing.ui.theme.JarvisTextMuted
import kotlin.math.roundToInt

/**
 * 設定頁：
 * 調整每日播報時間（含提前 5 分鐘預載）、TTS 播報則數、語音速度、GitHub Pages 資料網址與實測按鈕。
 */
@Composable
fun SettingsScreen(
    onSaveSettings: (enabled: Boolean, hour: Int, minute: Int, count: Int, speed: Float, url: String) -> Unit,
    onTestPlayNow: () -> Unit,
    onTestAlarm10Sec: () -> Unit,
    onOpenOnboarding: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { PrefsStore(context) }

    var alarmEnabled by remember { mutableStateOf(prefs.alarmEnabled) }
    var alarmHour by remember { mutableIntStateOf(prefs.alarmHour) }
    var alarmMinute by remember { mutableIntStateOf(prefs.alarmMinute) }
    var briefingCount by remember { mutableIntStateOf(prefs.briefingCount) }
    var speechSpeed by remember { mutableFloatStateOf(prefs.speechSpeed) }
    var baseUrl by remember { mutableStateOf(prefs.baseUrl) }
    var feedbackMsg by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(JarvisBg)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "晨報系統設定",
            color = JarvisText,
            fontSize = 23.sp,
            fontWeight = FontWeight.Bold
        )

        // 1. 每日自動播報鬧鐘時間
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "每日自動播報鬧鐘",
                            color = JarvisText,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "準點響起前 5 分鐘會先預載雲端新聞與 MP3",
                            color = JarvisTextMuted,
                            fontSize = 14.sp
                        )
                    }
                    Switch(
                        checked = alarmEnabled,
                        onCheckedChange = { alarmEnabled = it }
                    )
                }

                Spacer(Modifier.height(12.dp))
                Text(
                    text = String.format("播報時間：%02d:%02d", alarmHour, alarmMinute),
                    color = JarvisCyan,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { alarmHour = (alarmHour + 23) % 24 },
                        modifier = Modifier.weight(1f)
                    ) { Text("時 -1") }
                    OutlinedButton(
                        onClick = { alarmHour = (alarmHour + 1) % 24 },
                        modifier = Modifier.weight(1f)
                    ) { Text("時 +1") }
                    OutlinedButton(
                        onClick = { alarmMinute = (alarmMinute + 55) % 60 },
                        modifier = Modifier.weight(1f)
                    ) { Text("分 -5") }
                    OutlinedButton(
                        onClick = { alarmMinute = (alarmMinute + 5) % 60 },
                        modifier = Modifier.weight(1f)
                    ) { Text("分 +5") }
                }
            }
        }

        // 2. 播報則數與語音速度
        Card(
            colors = CardDefaults.cardColors(containerColor = JarvisCard),
            border = BorderStroke(1.dp, JarvisBorder),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "備援 TTS 播報則數：$briefingCount 則",
                    color = JarvisText,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "當離線或改用手機內建中文語音朗讀時要念幾則標題",
                    color = JarvisTextMuted,
                    fontSize = 14.sp
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(15, 30, 45).forEach { countOption ->
                        OutlinedButton(
                            onClick = { briefingCount = countOption },
                            border = BorderStroke(
                                1.dp,
                                if (briefingCount == countOption) JarvisCyan else JarvisBorder
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "$countOption 則",
                                color = if (briefingCount == countOption) JarvisCyan else JarvisText
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                val speedDisplay = String.format("%.2fx", speechSpeed)
                Text(
                    text = "語音播放速度：$speedDisplay",
                    color = JarvisText,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                Slider(
                    value = speechSpeed,
                    onValueChange = {
                        speechSpeed = (it * 20f).roundToInt() / 20f
                    },
                    valueRange = 0.85f..1.50f
                )
            }
        }

        // 3. GitHub Pages 雲端資料網址
        Card(
            colors = CardDefaults.cardColors(containerColor = JarvisCard),
            border = BorderStroke(1.dp, JarvisBorder),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "雲端資料網址（GitHub Pages）",
                    color = JarvisText,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { baseUrl = PrefsStore.DEFAULT_BASE_URL }
                ) {
                    Text("恢復預設網址")
                }
            }
        }

        Button(
            onClick = {
                onSaveSettings(alarmEnabled, alarmHour, alarmMinute, briefingCount, speechSpeed, baseUrl)
                val preloadMin = (alarmHour * 60 + alarmMinute - 5 + 1440) % 1440
                val preloadStr = String.format("%02d:%02d", preloadMin / 60, preloadMin % 60)
                val alarmStr = String.format("%02d:%02d", alarmHour, alarmMinute)
                feedbackMsg = if (alarmEnabled) {
                    "已儲存！預載時間：$preloadStr，準點播報：$alarmStr"
                } else {
                    "已儲存設定（每日自動鬧鐘目前已關閉）"
                }
            },
            colors = ButtonDefaults.buttonColors(containerColor = JarvisCyan),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
        ) {
            Text(
                text = "💾 儲存設定並更新鬧鐘排程",
                color = JarvisBg,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
        }

        if (feedbackMsg != null) {
            Text(
                text = feedbackMsg!!,
                color = JarvisGreen,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        // 4. 測試與權限檢查區
        Card(
            colors = CardDefaults.cardColors(containerColor = JarvisCard),
            border = BorderStroke(1.dp, JarvisBorder),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "測試與權限診斷",
                    color = JarvisText,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                Button(
                    onClick = onTestPlayNow,
                    colors = ButtonDefaults.buttonColors(containerColor = JarvisCyanDim),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("🎧 立即測試播放晨報（MP3 / TTS）", color = JarvisCyan, fontSize = 15.sp)
                }
                OutlinedButton(
                    onClick = {
                        onTestAlarm10Sec()
                        feedbackMsg = "已設定 10 秒後響鈴測試！請先鎖定螢幕或切回桌面等候。"
                    },
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(12.dp)
                ) {
                    Text("⏰ 測試 10 秒後精確鬧鐘自動播報", fontSize = 15.sp)
                }
                OutlinedButton(
                    onClick = onOpenOnboarding,
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(12.dp)
                ) {
                    val exactTxt = if (AlarmScheduler.canScheduleExact(context)) "已授權" else "未授權"
                    Text("🛡️ 重開權限引導與防殺設定（精確鬧鐘：$exactTxt）", fontSize = 14.sp)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}
