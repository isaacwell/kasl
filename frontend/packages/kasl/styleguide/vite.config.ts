import tailwindcss from '@tailwindcss/vite';
import react from '@vitejs/plugin-react';
import path from 'node:path';
import { defineConfig } from 'vite';
import { fakeAdminApi } from './fake-api.ts';

/**
 * 스타일 가이드 페이지(개발 전용)의 Vite 설정. `./kasl-repo styleguide dev`가 띄운다(포트는 KASL_STYLEGUIDE_PORT).
 * 패키지의 빌드(`tsc -p tsconfig.build.json`)는 `src`만 내보내므로 이 폴더는 배포되는 번들에 들어가지 않는다.
 * 포트는 다른 작업과 겹치지 않게 환경 변수로 바꿀 수 있다.
 */
const port = Number(process.env['KASL_STYLEGUIDE_PORT'] ?? 5330);

export default defineConfig({
  root: import.meta.dirname,
  // 백엔드 없이 인증 화면까지 보도록 가짜 관리자 API를 끼운다(개발 전용)
  plugins: [react(), tailwindcss(), fakeAdminApi()],
  // 에디터는 나중에 불러오는 번들이다. 그 의존성을 처음부터 미리 묶어 두어 첫 화면에서 다시 불러오는 일이 없게 한다
  optimizeDeps: { entries: ['index.html', '../src/editor/EditorImpl.tsx'] },
  server: { host: '127.0.0.1', port },
  preview: { host: '127.0.0.1', port },
  // 빌드는 E2E용 개발 모드 번들에만 쓴다(`scripts/e2e-styleguide.js`가 개발 모드·최소화 끔·소스맵과 출력 폴더를 정한다).
  // 입구는 관리자 견본(`index.html`), 공개 토큰 견본(`public.html`), 구매자의 주문 화면 견본(`orders.html`)이다. 출력은 저장소 루트의 `build/styleguide-e2e` 아래다:
  // 패키지 안에 두면 Tailwind가 이 폴더를 소스로 훑고(`styleguide.css`의 `@source './'`), 린트·용어 검사가 번들을 읽는다
  build: {
    rolldownOptions: {
      input: {
        index: path.join(import.meta.dirname, 'index.html'),
        public: path.join(import.meta.dirname, 'public.html'),
        orders: path.join(import.meta.dirname, 'orders.html'),
      },
    },
  },
});
