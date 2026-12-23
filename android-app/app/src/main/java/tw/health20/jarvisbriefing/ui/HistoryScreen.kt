package tw.health20.jarvisbriefing.ui

import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tw.health20.jarvisbriefing.data.DEFAULT_DEPARTMENTS
import tw.health20.jarvisbriefing.data.DepartmentItem
import tw.health20.jarvisbriefing.data.PrefsStore
import tw.health20.jarvisbriefing.data.SavedTopicItem
import tw.health20.jarvisbriefing.ui.components.Button3DVariant
import tw.health20.jarvisbriefing.ui.components.Elevated3DCard
import tw.health20.jarvisbriefing.ui.components.Gradient3DButton
import tw.health20.jarvisbriefing.ui.theme.LocalAppPalette
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * 「我的題庫」分頁：
 * - 頂部提供「全部題庫（重設篩選）」與「刪除指定日期前收藏」按鈕
 * - 提供 12 大醫療科別下拉篩選與即時多關鍵字搜尋功能
 */
@Composable
fun HistoryScreen(
    savedTopicMap: Map<String, SavedTopicItem>,
    departments: List<DepartmentItem>,
    onOpenUrl: (String) -> Unit,
    onUpdateTopicDepartment: (link: String, deptId: Int, deptName: String) -> Unit,
    onRemoveTopic: (link: String) -> Unit,
    onRemoveTopicsBeforeDate: (cutoffDateYmd: String) -> Int
) {
    val context = LocalContext.current
    val palette = LocalAppPalette.current
    val deptList = remember(departments) {
        if (departments.isNotEmpty()) departments else DEFAULT_DEPARTMENTS
    }

    var filterDeptId by remember { mutableIntStateOf(0) } // 0 = 全部科別
    var filterMenuExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var pendingCutoffDate by remember { mutableStateOf<String?>(null) }
    var deleteFeedbackMsg by remember { mutableStateOf<String?>(null) }

    val allSavedItems = remember(savedTopicMap) {
        savedTopicMap.values.sortedByDescending { it.savedAtMs }
    }

    val filteredSavedItems = remember(allSavedItems, filterDeptId, searchQuery) {
        val tokens = searchQuery.trim().lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
        allSavedItems.filter { item ->
            val passDept = (filterDeptId == 0) || (item.deptId == filterDeptId)
            if (!passDept) return@filter false
            if (tokens.isEmpty()) return@filter true
            val haystack = buildString {
                append(item.titleZh).append(' ')
                append(item.titleOriginal).append(' ')
                append(item.summary).append(' ')
                append(item.source).append(' ')
                append(item.deptName).append(' ')
                append(item.note)
            }.lowercase()
            tokens.all { tk -> haystack.contains(tk) }
        }
    }

    val currentFilterLabel = remember(filterDeptId, deptList, allSavedItems) {
        if (filterDeptId == 0) {
            "全部科別（${allSavedItems.size} 則）"
        } else {
            val d = deptList.find { it.id == filterDeptId }
            val cnt = allSavedItems.count { it.deptId == filterDeptId }
            if (d != null) "${d.id} ${d.name}（$cnt 則）" else "全部科別"
        }
    }

    fun openCutoffDatePicker() {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Taipei"))
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                pendingCutoffDate = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, dayOfMonth)
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "我的題庫",
                color = palette.text,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Gradient3DButton(
                    onClick = {
                        filterDeptId = 0
                        searchQuery = ""
                        deleteFeedbackMsg = null
                    },
                    variant = Button3DVariant.PRIMARY,
                    cornerRadius = 13.dp,
                    minHeight = 48.dp,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "📁 全部題庫（${allSavedItems.size}）",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
                Gradient3DButton(
                    onClick = { openCutoffDatePicker() },
                    enabled = allSavedItems.isNotEmpty(),
                    variant = Button3DVariant.DANGER,
                    cornerRadius = 13.dp,
                    minHeight = 48.dp,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "🗑️ 刪除過期收藏",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }

        if (deleteFeedbackMsg != null) {
            item {
                Elevated3DCard(
                    borderColor = palette.green,
                    borderWidth = 1.5.dp,
                    cornerRadius = 13.dp,
                    elevation = 4.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = deleteFeedbackMsg!!,
                            color = palette.green,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { deleteFeedbackMsg = null }) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "關閉提示",
                                tint = palette.textMuted
                            )
                        }
                    }
                }
            }
        }

        // 科別篩選立體下拉選單（「全部科別」或 12 大科）
        item {
            Box(modifier = Modifier.fillMaxWidth()) {
                Gradient3DButton(
                    onClick = { filterMenuExpanded = true },
                    variant = Button3DVariant.SECONDARY,
                    cornerRadius = 14.dp,
                    minHeight = 52.dp,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "科別篩選：$currentFilterLabel",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Filled.ArrowDropDown,
                        contentDescription = "選擇科別篩選",
                        tint = palette.primary
                    )
                }

                DropdownMenu(
                    expanded = filterMenuExpanded,
                    onDismissRequest = { filterMenuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "全部科別（${allSavedItems.size} 則）",
                                fontSize = 16.sp,
                                fontWeight = if (filterDeptId == 0) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        onClick = {
                            filterDeptId = 0
                            filterMenuExpanded = false
                        }
                    )
                    deptList.forEach { dept ->
                        val cnt = allSavedItems.count { it.deptId == dept.id }
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "${dept.id} ${dept.name}（$cnt 則）",
                                    fontSize = 16.sp,
                                    fontWeight = if (filterDeptId == dept.id) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            onClick = {
                                filterDeptId = dept.id
                                filterMenuExpanded = false
                            }
                        )
                    }
                }
            }
        }

        // 即時關鍵字搜尋欄（支援多關鍵字空白分隔，並與科別篩選聯動）
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Elevated3DCard(
                    cornerRadius = 14.dp,
                    elevation = 4.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = {
                            Text(
                                text = "搜尋題庫關鍵字（標題、來源、摘要）",
                                color = palette.textMuted,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = "搜尋題庫",
                                tint = palette.primary
                            )
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "清除搜尋",
                                        tint = palette.textMuted
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(20.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = palette.primary,
                            unfocusedBorderColor = palette.border.copy(alpha = 0.65f),
                            focusedContainerColor = palette.card,
                            unfocusedContainerColor = palette.surfaceSoft.copy(alpha = 0.55f),
                            focusedTextColor = palette.text,
                            unfocusedTextColor = palette.text,
                            cursorColor = palette.primary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (searchQuery.isNotBlank()) {
                    Text(
                        text = "搜尋「${searchQuery.trim()}」：共 ${filteredSavedItems.size} 則",
                        color = palette.primary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        if (filteredSavedItems.isEmpty()) {
            item {
                val hint = when {
                    allSavedItems.isEmpty() ->
                        "目前「我的題庫」還是空的。請到「今日晨報」挑選科別並點「☐ 收入題庫」！"
                    searchQuery.isNotBlank() ->
                        "找不到包含「${searchQuery.trim()}」的題庫新聞，請嘗試其他關鍵字或清除搜尋。"
                    else ->
                        "此科別目前沒有收錄新聞，請改選「全部科別」或到今日晨報加入。"
                }
                EmptyHintCard(hint)
            }
        } else {
            items(filteredSavedItems, key = { it.link }) { item ->
                SavedTopicCard(
                    item = item,
                    departments = deptList,
                    onOpenUrl = { onOpenUrl(item.link) },
                    onChangeDepartment = { deptId, deptName ->
                        onUpdateTopicDepartment(item.link, deptId, deptName)
                    },
                    onRemove = { onRemoveTopic(item.link) }
                )
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    // 確認刪除指定日期以前收藏的對話框
    val cutoff = pendingCutoffDate
    if (cutoff != null) {
        val matchCount = allSavedItems.count { item ->
            val d = PrefsStore.resolveTopicDateYmd(item)
            d.isNotEmpty() && d < cutoff
        }
        AlertDialog(
            onDismissRequest = { pendingCutoffDate = null },
            shape = RoundedCornerShape(28.dp),
            containerColor = palette.card,
            title = {
                Text(
                    text = if (matchCount > 0) "確認刪除舊收藏" else "無可刪除的舊收藏",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = if (matchCount > 0) {
                        "確定要刪除收錄日期早於 $cutoff（不含當日）的收藏嗎？\n\n將刪除共 $matchCount 則收藏，並同步更新至雲端題庫。"
                    } else {
                        "目前沒有收錄日期早於 $cutoff 的收藏新聞。"
                    },
                    fontSize = 15.sp,
                    lineHeight = 22.sp
                )
            },
            confirmButton = {
                if (matchCount > 0) {
                    Gradient3DButton(
                        onClick = {
                            val deletedCount = onRemoveTopicsBeforeDate(cutoff)
                            pendingCutoffDate = null
                            deleteFeedbackMsg = "✅ 已刪除早於 $cutoff 的 $deletedCount 則收藏"
                        },
                        variant = Button3DVariant.DANGER,
                        cornerRadius = 11.dp,
                        minHeight = 40.dp,
                        depth = 3.dp,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)
                    ) {
                        Text("確認刪除（$matchCount 則）", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                } else {
                    Gradient3DButton(
                        onClick = { pendingCutoffDate = null },
                        variant = Button3DVariant.PRIMARY,
                        cornerRadius = 11.dp,
                        minHeight = 40.dp,
                        depth = 3.dp,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        Text("了解", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = if (matchCount > 0) {
                {
                    Gradient3DButton(
                        onClick = { pendingCutoffDate = null },
                        variant = Button3DVariant.SECONDARY,
                        cornerRadius = 11.dp,
                        minHeight = 40.dp,
                        depth = 3.dp,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)
                    ) {
                        Text("取消", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            } else null
        )
    }
}

@Composable
private fun SavedTopicCard(
    item: SavedTopicItem,
    departments: List<DepartmentItem>,
    onOpenUrl: () -> Unit,
    onChangeDepartment: (deptId: Int, deptName: String) -> Unit,
    onRemove: () -> Unit
) {
    val palette = LocalAppPalette.current
    var menuExpanded by remember { mutableStateOf(false) }

    Elevated3DCard(
        isSaved = true,
        elevation = 8.dp,
        cornerRadius = 16.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(palette.starPillBg)
                        .border(1.dp, palette.clayRim.copy(alpha = if (palette.isLight) 0.85f else 0.25f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "★".repeat(item.stars.coerceIn(1, 5)) + "  ${item.stars}星",
                        color = palette.amber,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(palette.pillBg)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "收錄日：${item.savedDate}",
                        color = palette.textMuted,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Text(
                text = item.titleZh,
                color = palette.text,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 28.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenUrl)
            )

            if ((item.lang == "en" || item.lang == "ja") && item.titleOriginal.isNotBlank() && item.titleOriginal != item.titleZh) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = item.titleOriginal,
                    color = palette.enSubtitle,
                    fontSize = 15.sp,
                    lineHeight = 21.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenUrl)
                )
            }

            Spacer(Modifier.height(8.dp))
            Text(
                text = "${item.source}  ·  ${item.publishedDisplay}",
                color = palette.textMuted,
                fontSize = 14.sp
            )

            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Gradient3DButton(
                    onClick = onRemove,
                    variant = Button3DVariant.SUCCESS,
                    cornerRadius = 13.dp,
                    minHeight = 52.dp,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "☑ 已收入題庫",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }

                Box(modifier = Modifier.weight(1.1f)) {
                    Gradient3DButton(
                        onClick = { menuExpanded = true },
                        variant = Button3DVariant.SECONDARY,
                        cornerRadius = 13.dp,
                        minHeight = 52.dp,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "${item.deptId} ${item.deptName}",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = Icons.Filled.ArrowDropDown,
                            contentDescription = "變更科別",
                            tint = palette.text
                        )
                    }

                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        departments.forEach { dept ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "${dept.id} ${dept.name}",
                                        fontSize = 16.sp,
                                        fontWeight = if (dept.id == item.deptId) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onChangeDepartment(dept.id, dept.name)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyHintCard(text: String) {
    val palette = LocalAppPalette.current
    Elevated3DCard(
        cornerRadius = 16.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = text,
            color = palette.textMuted,
            fontSize = 16.sp,
            modifier = Modifier.padding(20.dp)
        )
    }
}
