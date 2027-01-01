import { kaslVitestConfig } from '@isaacwell/kasl-config/vitest';

/*
 * 판매하는 사이트로 빌드한 데모의 테스트(`npm run test:selling`). KASL 기본 테스트는 정해진 폴더에 사이트를 빌드하므로 기본 데모의
 * 테스트(`vitest.config.ts`)와 동시에 실행하지 않고 따로 실행한다.
 */
export default kaslVitestConfig({
  test: {
    include: ['test-selling/**/*.test.ts'],
    exclude: ['test/**'],
    // 앞의 것은 빌드(`vite.config.ts`)가, 뒤의 것은 테스트가 직접 가져오는 `src/site.ts`가 읽는다
    env: { SPRING_PROFILES_ACTIVE: 'selling', VITE_DEMO_SELLING: 'true' },
  },
});
