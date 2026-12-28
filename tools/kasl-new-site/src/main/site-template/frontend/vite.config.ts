import { kasl } from '@isaacwell/kasl/vite';
import { defineConfig } from 'vite';

/*
 * 프론트 빌드 설정. `kasl()`이 `src/site.ts`로 진입 HTML·진입 파일을 만들고 공개 번들과 관리자 번들, 고정 페이지의
 * 프리렌더, 서버가 읽는 `dist/kasl-manifest.json`을 만든다. 개발 서버의 포트는 `KASL_DEV_PORT`(기본 5173), 백엔드 주소는
 * `KASL_DEV_BACKEND`(기본 http://localhost:8080)로 바꾼다.
 */
export default defineConfig({ plugins: [kasl()] });
