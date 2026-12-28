import { defineConfig } from 'vitest/config';

export default defineConfig({
  test: {
    // 화면 테스트만 파일 머리의 `@vitest-environment jsdom`으로 jsdom을 쓴다
    environment: 'node',
    include: ['test/**/*.test.{ts,tsx}'],
    setupFiles: ['test/setup.ts'],
    restoreMocks: true,
    testTimeout: 60_000,
  },
});
