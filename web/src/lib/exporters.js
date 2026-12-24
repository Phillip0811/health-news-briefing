// 選題庫匯出：Excel CSV、文字清單、JSON 備份
const isForeign = (it) => it.lang === 'en' || it.lang === 'ja';
const bySavedDesc = (a, b) => String(b.savedAt || '').localeCompare(String(a.savedAt || ''));

export function groupByDept(items, departments) {
  return departments
    .map((dept) => ({
      dept,
      items: items.filter((it) => Number(it.deptId) === Number(dept.id)).sort(bySavedDesc),
    }))
    .filter((group) => group.items.length > 0);
}

const csvCell = (val) => `"${String(val ?? '').replace(/"/g, '""')}"`;

export function toCsv(items, departments) {
  const header = ['科別編號', '醫療科別', '星等', '中文標題', '英文原標題', '來源', '發布時間', '收錄日期', '備註', '原文連結'];
  const rows = groupByDept(items, departments).flatMap(({ dept, items: group }) =>
    group.map((it) => [
      it.deptId, dept.name, `${it.stars}星`, it.titleZh, isForeign(it) ? it.titleOrig : '',
      it.source, it.published, it.savedDate, it.note || '', it.link,
    ]),
  );
  return '\uFEFF' + [header, ...rows].map((r) => r.map(csvCell).join(',')).join('\r\n');
}

export function toText(items, departments, today) {
  const lines = [`【《健康2.0》選題庫整理｜${today}】`];
  for (const { dept, items: group } of groupByDept(items, departments)) {
    lines.push(`\n■ ${dept.id} ${dept.name}（${group.length} 則）`);
    group.forEach((it, i) => {
      const note = it.note ? `【備註：${it.note}】` : '';
      lines.push(`${i + 1}. ${it.titleZh}（${it.source}）${note}\n   ${it.link}`);
    });
  }
  return lines.join('\n');
}

export function download(filename, text, type) {
  const url = URL.createObjectURL(new Blob([text], { type }));
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  a.click();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}
