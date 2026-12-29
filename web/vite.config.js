import { createReadStream } from 'node:fs';
import { resolve } from 'node:path';
import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';
import { viteSingleFile } from 'vite-plugin-singlefile';

// 開發模式（npm run dev）直接讀取 ../docs 的當日資料與音檔
const serveDocs = {
  name: 'serve-docs',
  configureServer(server) {
    server.middlewares.use((req, res, next) => {
      const name = (req.url || '').split('?')[0].slice(1);
      if (!/^(today\.json|briefing_timeline\.json|briefing(_intro)?\.mp3)$/.test(name)) return next();
      createReadStream(resolve(import.meta.dirname, '../docs', name))
        .on('error', () => { res.statusCode = 404; res.end(); })
        .pipe(res);
    });
  },
};

export default defineConfig({
  plugins: [react(), viteSingleFile(), serveDocs],
});
