import { kasl } from '@isaacwell/kasl/vite';
import tailwindcss from '@tailwindcss/vite';
import react from '@vitejs/plugin-react';
import path from 'node:path';
import { defineConfig } from 'vite';
import { siteConfig } from './src/generated/build-settings.ts';

// 사이트의 vite.config.ts와 같은 모양이다. 플러그인 검사용 견본이라 일부러 깨뜨리는 스위치가 있다.
const brokenTokens = process.env['VITE_KASL_BREAK'] === 'contrast';
// 번들에 들어가는 가짜 npm 패키지: 평소에는 MIT, 'gpl'이면 GPL (라이선스 검사)
const extra = process.env['VITE_KASL_BREAK'] === 'gpl' ? 'fake-gpl' : 'fake-mit';

export default defineConfig({
  resolve: {
    alias: {
      '@kasl-fixture/extra': path.resolve(
        import.meta.dirname,
        `../fake-packages/${extra}/index.js`,
      ),
    },
  },
  plugins: [
    react(),
    tailwindcss(),
    kasl({
      siteConfig,
      tokens: [brokenTokens ? 'src/styles/tokens-low-contrast.css' : 'src/styles/tokens.css'],
    }),
  ],
});
