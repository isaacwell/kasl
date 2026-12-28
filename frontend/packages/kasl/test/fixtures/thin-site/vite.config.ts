import { kasl } from '@isaacwell/kasl/vite';
import { defineConfig } from 'vite';

// 사이트 선언 방식에서는 플러그인 한 줄이면 된다
export default defineConfig({ plugins: [kasl()] });
