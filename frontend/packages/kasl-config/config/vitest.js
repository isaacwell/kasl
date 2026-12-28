import { defineConfig, mergeConfig } from 'vitest/config';

/**
 * KASL 사이트 프론트의 Vitest 설정. 사이트의 `vitest.config.ts`는 `export default kaslVitestConfig();` 한 줄이다.
 *
 * - 화면 테스트는 파일 머리의 `@vitest-environment jsdom`으로 jsdom을 쓰고, 나머지는 Node에서 돈다.
 * - `test/**\/*.test.{ts,tsx}`를 돈다. `test/kasl.test.ts`의 `kaslSuites()`(`@isaacwell/kasl/testing`)가 사이트를 한 번 빌드한다.
 *
 * @param {import('vitest/config').ViteUserConfig} [overrides] 사이트가 더하거나 바꿀 설정
 * @returns {import('vitest/config').ViteUserConfig}
 */
export function kaslVitestConfig(overrides = {}) {
  return mergeConfig(
    defineConfig({
      test: {
        environment: 'node',
        include: ['test/**/*.test.{ts,tsx}'],
        restoreMocks: true,
        testTimeout: 30_000,
        // `kaslSuites()`가 사이트의 `src/site.ts`(와 그것이 가져오는 .tsx)를 불러온다. 사이트에서는 `@isaacwell/kasl`이
        // node_modules에 있어 Node가 그대로 읽으므로(.tsx를 모른다) Vite가 변환하게 패키지를 안으로 들인다
        server: { deps: { inline: [/@isaacwell[/\\]kasl[/\\]/] } },
      },
    }),
    overrides,
  );
}
