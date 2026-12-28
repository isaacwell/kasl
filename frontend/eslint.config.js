import {
  combinedDateTime,
  disabledWhileSubmitting,
  handmadeNumberField,
  kaslEslint,
  screenFiles,
} from '@isaacwell/kasl-config/eslint';

// 코드가 옮기는 초점은 그 화면을 그리는 커밋 안에서 옮긴다(useLayoutEffect). useEffect는 화면이 보인 뒤(비동기 응답으로
// 그린 커밋이면 다음 작업 틈)에 돌 수 있어, 그 사이 사용자가 옮긴 초점이나 다른 화면의 초점 이동을 늦게 덮어쓰고,
// 단위 테스트도 부하가 클 때만 실패한다. 일부러 늦게 옮기는 곳만 이유를 적고 그 줄을 끈다
const focusInEffect = {
  selector:
    "CallExpression[callee.name='useEffect'] > ArrowFunctionExpression CallExpression:matches([callee.name='focusByCode'], [callee.property.name='focus'])",
  message:
    '초점 이동은 useLayoutEffect에서 합니다. useEffect는 화면이 보인 뒤에 돌아 사용자나 다른 코드가 옮긴 초점을 덮어쓸 수 있습니다',
};

export default [
  {
    ignores: [
      '**/dist/**',
      '**/coverage/**',
      '**/test-results/**',
      '**/playwright-report/**',
      // 테스트가 잠시 두는 복사본(site-plugin.test.ts의 thin-site 견본 등). git도 무시한다
      'packages/kasl/build/**',
      // OpenAPI 명세에서 만든 타입 (`./kasl-repo build`)
      'packages/kasl/src/api/generated/**',
      'packages/kasl/src/board/generated/**',
      'packages/kasl/src/member/generated/**',
      'packages/kasl/src/ai/generated/**',
      // swizzle로 사이트에 놓일 견본(패키지 이름으로 자기 자신을 가져온다). 데모 사이트의 src/ui/SiteLayout.tsx가 같은 모양이다
      'packages/kasl/swizzle/**',
      // 공유 설정(JS)의 타입 선언. 사이트의 tsconfig가 가져다 검사한다(데모 사이트의 vitest.config.ts 등)
      'packages/kasl-config/config/*.d.ts',
    ],
  },
  ...kaslEslint({ tsconfigRootDir: import.meta.dirname }),
  // 스타일 가이드(개발 전용 견본 화면)와 E2E는 견본 문구를 일부러 적어 넣는다. E2E는 글자 색 기능을 테스트할 색 값도 적는다
  {
    files: ['packages/kasl/styleguide/**', 'packages/kasl/e2e/**'],
    rules: { 'kasl/no-hardcoded-text': 'off', 'kasl/no-admin-in-public': 'off' },
  },
  {
    files: ['packages/kasl/e2e/**'],
    rules: { '@typescript-eslint/no-non-null-assertion': 'off', 'kasl/no-raw-color': 'off' },
  },
  {
    files: ['packages/kasl/src/**/*.{ts,tsx}'],
    rules: { 'no-restricted-syntax': ['error', focusInEffect] },
  },
  // 같은 규칙의 항목은 합쳐지지 않으므로 화면에는 모두 함께 적는다. 수 입력란과 날짜·시각은 코어에서는 공개 화면에서도 본다
  {
    files: ['packages/kasl/src/**/*.tsx'],
    ignores: screenFiles.ignores,
    rules: {
      'no-restricted-syntax': [
        'error',
        focusInEffect,
        disabledWhileSubmitting,
        handmadeNumberField,
        combinedDateTime,
      ],
    },
  },
  // `/ui`·`/headless`는 백엔드 없이 쓴다: 서버·사이트 쪽 소스와 라우터·서버 상태 라이브러리를 가져오지 않는다.
  // 끝까지 따라가 보는 것은 `packages/kasl/test/entry-boundaries.test.ts`다
  {
    files: ['packages/kasl/src/ui/**', 'packages/kasl/src/headless/**'],
    rules: {
      'no-restricted-imports': [
        'error',
        {
          paths: [
            {
              name: 'react-router',
              message: '/ui·/headless는 라우터에 기댈 수 없습니다. 링크는 useRenderLink()를 쓰세요',
            },
            { name: 'react-router/dom', message: '/ui·/headless는 라우터에 기댈 수 없습니다' },
            {
              name: '@tanstack/react-query',
              message: '/ui·/headless는 서버 상태 라이브러리에 기댈 수 없습니다',
            },
          ],
          patterns: [
            {
              regex:
                '^(?:\\.\\./)+(?:api|site|site-ui|routing|config|admin|member|board|ai|vite|prerender|testing|cli)/',
              message:
                '/ui·/headless는 서버·사이트 쪽 코드를 가져올 수 없습니다. 그런 부품은 src/site/에 두세요',
            },
            {
              regex: '^(?:\\.\\./)+theme/tokens\\.ts$',
              message: '토큰 파일 처리기(postcss)는 빌드 도구에서만 쓸 수 있습니다',
            },
          ],
        },
      ],
    },
  },
];
