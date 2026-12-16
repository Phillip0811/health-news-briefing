package tw.health20.jarvisbriefing.ui

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tw.health20.jarvisbriefing.data.DEFAULT_DEPARTMENTS
import tw.health20.jarvisbriefing.data.DailyBriefing
import tw.health20.jarvisbriefing.data.DepartmentItem
import tw.health20.jarvisbriefing.data.NewsArticle
import tw.health20.jarvisbriefing.data.SavedTopicItem
import tw.health20.jarvisbriefing.ui.components.Button3DVariant
import tw.health20.jarvisbriefing.ui.components.Elevated3DCard
import tw.health20.jarvisbriefing.ui.components.Gradient3DButton
import tw.health20.jarvisbriefing.ui.theme.LocalAppPalette

/**
 * 「我的題庫」與歷史簡報分頁：
 * - 預設顯示「我的題庫」，上方提供科別選單可選「全部科別」或「8 大科別」
 * - 亦可切換至「歷史日期」回顧過去儲存在本機的各日健康新聞簡報
 */
@Composable
fun HistoryScreen(
    historyDates: List<String>,
    selectedDate: String?,
    selectedBriefing: DailyBriefing?,
    savedTopicMap: Map<String, SavedTopicItem>,
    departments: List<DepartmentItem>,
    onSelectDate: (String) -> Unit,
    onClearDate: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onToggleTopicBank: (article: NewsArticle, deptId: Int, deptName: String) -> Unit,
    onUpdateTopicDepartment: (link: String, deptId: Int, deptName: String) -> Unit,
    onRemoveTopic: (link: String) -> Unit
) {
    val palette = LocalAppPalette.current
    val deptList = remember(departments) {
        if (departments.isNotEmpty()) departments else DEFAULT_DEPARTMENTS
    }

    // true = 我的題庫；false = 歷史日期簡報
    var showTopicBank by remember { mutableStateOf(true) }
    var filterDeptId by remember { mutableIntStateOf(0) } // 0 = 全部科別
    var filterMenuExpanded by remember { mutableStateOf(false) }

    val allSavedItems = remember(savedTopicMap) {
        savedTopicMap.values.sortedByDescending { it.savedAtMs }
    }

    val filteredSavedItems = remember(allSavedItems, filterDeptId) {
        if (filterDeptId == 0) allSavedItems
        else allSavedItems.filter { it.deptId == filterDeptId }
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
                    onClick = { showTopicBank = true },
                    variant = if (showTopicBank) Button3DVariant.PRIMARY else Button3DVariant.SECONDARY,
                    cornerRadius = 13.dp,
                    minHeight = 48.dp,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "📁 我的題庫（${allSavedItems.size}）",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
                Gradient3DButton(
                    onClick = { showTopicBank = false },
                    variant = if (!showTopicBank) Button3DVariant.PRIMARY else Button3DVariant.SECONDARY,
                    cornerRadius = 13.dp,
                    minHeight = 48.dp,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "📅 歷史日期（${historyDates.size}）",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }

        if (showTopicBank) {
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

            if (filteredSavedItems.isEmpty()) {
                item {
                    val hint = if (allSavedItems.isEmpty()) {
                        "目前「我的題庫」還是空的。請到「今日晨報」挑選科別並點「☐ 收入題庫」！"
                    } else {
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
        } else if (selectedDate != null && selectedBriefing != null) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${selectedBriefing.date} ${selectedBriefing.weekday}（共 ${selectedBriefing.totalCount} 則）",
                        color = palette.primary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Gradient3DButton(
                        onClick = onClearDate,
                        variant = Button3DVariant.SECONDARY,
                        cornerRadius = 12.dp,
                        minHeight = 42.dp,
                        depth = 3.dp,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text("← 返回列表", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            items(selectedBriefing.articles, key = { it.link }) { art ->
                val saved = savedTopicMap[art.link]
                NewsArticleCard(
                    article = art,
                    departments = deptList,
                    isSaved = saved != null,
                    currentDeptId = saved?.deptId ?: art.suggestedDepartmentId,
                    onOpenUrl = { onOpenUrl(art.link) },
                    onToggleSave = { deptId, deptName ->
                        onToggleTopicBank(art, deptId, deptName)
                    },
                    onChangeDepartment = { deptId, deptName ->
                        if (saved != null) {
                            onUpdateTopicDepartment(art.link, deptId, deptName)
                        }
                    }
                )
            }
        } else {
            if (historyDates.isEmpty()) {
                item {
                    EmptyHintCard("本機尚無歷史簡報紀錄，載入一次今日晨報後就會自動保存近 30 天紀錄。")
                }
            } else {
                items(historyDates) { dateStr ->
                    Elevated3DCard(
                        cornerRadius = 14.dp,
                        elevation = 5.dp,
                        onClick = { onSelectDate(dateStr) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "📰 $dateStr 健人晨報",
                                color = palette.text,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "查看 →",
                                color = palette.primary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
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
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "★".repeat(item.stars.coerceIn(1, 5)) + "  ${item.stars}星",
                    color = palette.amber,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "收錄日：${item.savedDate}",
                    color = palette.textMuted,
                    fontSize = 13.sp
                )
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
