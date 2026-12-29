// 12 科歸為 5 組，供頁首圓環、卡片配色與科別篩選共用
export const GROUPS = [
  { key: 'heart', label: '心血管神經', depts: [1, 4] },
  { key: 'growth', label: '腫瘤代謝', depts: [5, 7, 8] },
  { key: 'body', label: '骨科腸胃', depts: [2, 3, 9] },
  { key: 'breath', label: '感染婦幼', depts: [6, 10, 11] },
  { key: 'mind', label: '精神', depts: [12] },
];

const keyByDept = new Map(GROUPS.flatMap((g) => g.depts.map((d) => [d, g.key])));
export const groupOf = (deptId) => keyByDept.get(Number(deptId)) || 'body';

// 篩選值：'all'、科別編號，或 'g:群組'
export function matchesDept(article, value) {
  if (value === 'all') return true;
  if (value.startsWith('g:')) return groupOf(article.suggested_department_id) === value.slice(2);
  return String(article.suggested_department_id) === value;
}
