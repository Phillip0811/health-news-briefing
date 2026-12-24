// 將打包完成的單一 HTML 複製成 build_site.py 使用的版型
import { readFileSync, writeFileSync } from 'node:fs';

const TOKEN = '__BRIEFING_DATA__';
const html = readFileSync(new URL('../dist/index.html', import.meta.url), 'utf8');
if (html.split(TOKEN).length !== 2) {
  throw new Error(`版型必須剛好包含一個 ${TOKEN} 佔位符`);
}
writeFileSync(new URL('../../templates/index.html', import.meta.url), html);
console.log(`templates/index.html 已更新（${Math.round(html.length / 1024)} KB）`);
