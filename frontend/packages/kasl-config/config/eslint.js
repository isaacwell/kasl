import js from '@eslint/js';
import prettier from 'eslint-config-prettier';
import jsxA11y from 'eslint-plugin-jsx-a11y';
import reactHooks from 'eslint-plugin-react-hooks';
import globals from 'globals';
import tseslint from 'typescript-eslint';
import kasl from '../rules/index.js';

const TS_FILES = ['**/*.ts', '**/*.tsx', '**/*.mts'];
const TEST_FILES = ['**/*.test.ts', '**/*.test.tsx', '**/test/**'];

/**
 * E2E에서 OS마다 뜻이 달라지는 키를 직접 누르지 않게 한다. macOS에서는 `Control+End`가 문서 끝으로 가지 않고
 * (`Cmd+↓`), `Control+b`는 굵게가 아니라 커서를 한 글자 앞으로 옮긴다(굵게는 `Cmd+B`). 그래서 리눅스
 * 컨테이너에서 통과한 테스트가 맥에서 직접 돌리면 실패한다.
 * 편집 단축키는 `ControlOrMeta+…`, 문서 끝은 OS에 따라 고른 상수(`END_OF_DOCUMENT`)를 쓴다.
 * 부품이 직접 처리하는 키(표·피드의 `Control+Home` 등, 화면 코드가 `ctrlKey`를 본다)만 그 줄에 이유를 적고 끈다.
 */
export const e2eModifierKeyRule = {
  'no-restricted-syntax': [
    'error',
    {
      selector:
        'CallExpression[callee.property.name=/^(?:press|down|up)$/] > Literal[value=/^(?:Control|Meta)\\+/]',
      message:
        'OS마다 뜻이 다른 키입니다(macOS의 Control+End·Control+b는 다르게 동작합니다). 편집 단축키는 ControlOrMeta+…, 문서 끝은 END_OF_DOCUMENT를 쓰세요. 부품이 직접 처리하는 키면 이유를 적고 이 줄만 끄세요',
    },
  ],
};

/**
 * 보내는 동안 버튼에 `disabled`를 붙이지 않게 하는 `no-restricted-syntax` 항목. `disabled`가 붙는 순간 누른 버튼이 초점을 잃어
 * 화면 낭독기·키보드 사용자가 문서 처음으로 떨어진다 (KWCAG 6.1.2). 보내는 중임을 뜻하는 이름(`submitting`, `busy`, `saving`,
 * `sending`, `pending`)을 쓰는 버튼과 칸을 잡는다.
 * 같은 규칙을 다른 항목과 함께 켜는 설정(코어의 `eslint.config.js`)이 이 항목을 더해 쓴다: ESLint는 규칙의 항목을 합치지 않고 덮어쓴다.
 */
export const disabledWhileSubmitting = {
  selector:
    "JSXAttribute[name.name='disabled'] Identifier[name=/^(submitting|busy|saving|sending|pending)$/]",
  message:
    '보내는 동안에는 disabled 대신 aria-disabled를 쓰세요. disabled가 붙으면 누른 버튼이 초점을 잃습니다. 다시 누르는 것은 onClick의 preventDefault로 막으세요',
};

/**
 * 수 입력란을 화면마다 따로 만들지 않게 하는 `no-restricted-syntax` 항목. 직접 만든 입력란은 문자가 들어가고 천 단위 쉼표가 없으며,
 * `type="number"`는 휠로 값이 바뀐다. JSX 속성과, 펼쳐 넣는 객체(`{ inputMode: 'numeric' }`)를 함께 잡는다.
 * 인증 코드·우편번호·시각처럼 셈하지 않는 숫자는 이유를 적고 그 줄만 끈다. 켜는 자리는 관리자 화면(`adminScreenFiles`)이다.
 */
export const handmadeNumberField = {
  selector:
    ":matches(JSXAttribute[name.name='type'] Literal[value='number'], JSXAttribute[name.name='inputMode'] Literal[value=/^(numeric|decimal)$/], Property[key.name='inputMode'] Literal[value=/^(numeric|decimal)$/])",
  message:
    '사람 수·건수·금액·기간처럼 수를 받는 입력란은 NumberField(@isaacwell/kasl/ui, /admin)를 쓰세요. 숫자만 받고 천 단위 쉼표를 넣습니다. 인증 코드·우편번호·시각이면 이유를 적고 이 줄만 끄세요',
};

/**
 * 날짜와 시각을 한 칸(`type="datetime-local"`)으로 받지 않게 하는 `no-restricted-syntax` 항목. 선택 창이 오늘을 고른 것처럼 표시해
 * 시각만 누르면 날짜가 빈 채로 남고, 창에 닫는 버튼이 없다.
 */
export const combinedDateTime = {
  selector: "JSXAttribute[name.name='type'] Literal[value='datetime-local']",
  message:
    '날짜와 시각은 칸을 나눠 받습니다. DateTimeField나 DateTimePair(@isaacwell/kasl/admin)를 쓰세요. datetime-local은 시각만 고르고 닫으면 날짜가 빈 채로 남습니다',
};

/** `disabledWhileSubmitting`을 켜는 자리: 공개 화면과 관리자 화면의 코드(테스트는 넣지 않는다) */
export const screenFiles = {
  files: ['**/*.tsx'],
  ignores: ['**/e2e/**', ...TEST_FILES],
};

/** 관리자 화면의 코드. 화면 규칙에 `handmadeNumberField`와 `combinedDateTime`을 더 켠다 */
export const adminScreenFiles = {
  files: ['**/admin/**/*.tsx'],
  ignores: screenFiles.ignores,
};

/**
 * KASL 공통 ESLint 설정(flat config)을 만든다. 코어와 사이트가 같은 규칙을 쓴다.
 *
 * - TypeScript: typescript-eslint의 타입 정보를 쓰는 엄격 규칙
 * - React: 훅 규칙, 접근성(jsx-a11y 엄격)
 * - KASL 규칙: 색 직접 값·Tailwind 임의 값 금지, 한글 문구 직접 쓰기 금지, 입력 칸의 placeholder 금지
 *   (`accessibility-design-rules.md` 21), `requestAnimationFrame` 안의 초점 옮기기 금지(`useFocusAfterRender`를 쓴다),
 *   서버가 정화한 출력본이 아닌 문자열을 `RenderedHtml`로 단언하기 금지, 입력란이 있는 `AdminDialog`는 닫기 전에 묻기(`closeGuard`),
 *   그리고 아래의 경계 규칙
 *
 * 경계 규칙:
 * - `kasl/feature-boundaries`: 다른 기능 폴더는 진입 파일(`index.ts`, `admin/index.ts`)로만 가져온다.
 *   기능 폴더 밖(`src/app`, `src/admin`, `src/pages`, `src/ui`)에서 가져올 때도 같다. 기능의 문구 사전(`messages.ts`)은
 *   사이트 사전(`src/i18n.ts`)만 가져와 합친다.
 * - `kasl/no-admin-in-public`: 공개 화면 코드는 관리자 코드(`admin/` 아래 파일, `@isaacwell/kasl/admin`)를
 *   가져오지 않는다. 빌드의 번들 검사가 최종 판정을 하고, 이 규칙은 작성 중에 먼저 알려 준다.
 * - `kasl/no-core-internals`: 코어는 공개 진입점(`@isaacwell/kasl/api`, `/headless`, `/site` 등 패키지의
 *   `exports`에 있는 경로)으로만 가져온다. 내부 경로와 패키지 폴더를 가리키는 파일 경로는 막는다.
 *
 * 테스트 파일(`*.test.ts(x)`, `test/` 아래. `test/fixtures/`는 제외)에서는 공개·관리자 분리, 문구·색 규칙, `RenderedHtml` 단언 규칙을 끈다.
 * 기능 폴더 경계와 코어 내부 경로 규칙은 테스트에서도 켜 둔다(코어 패키지 안의 상대 경로는 원래 허용이다).
 *
 * @param {object} [options]
 * @param {string} [options.tsconfigRootDir] tsconfig를 찾기 시작할 폴더 (보통 `import.meta.dirname`)
 * @param {string} [options.featuresDir] 기능 폴더의 위치. 기본 `src/features`
 * @param {Record<string, string>} [options.aliases] 경로 별칭. 예: `{ '@/': 'src/' }`.
 *   별칭으로 쓴 경로에도 기능 폴더 경계와 공개·관리자 분리를 적용한다
 * @returns {import('eslint').Linter.Config[]}
 */
export function kaslEslint(options = {}) {
  const { tsconfigRootDir, featuresDir = 'src/features', aliases = {} } = options;

  return [
    { linterOptions: { reportUnusedDisableDirectives: 'error' } },

    // 설정 파일과 스크립트 (Node에서 도는 JS)
    {
      files: ['**/*.js', '**/*.mjs'],
      ...js.configs.recommended,
      languageOptions: { globals: globals.node },
    },

    ...tseslint.config({
      files: TS_FILES,
      extends: [js.configs.recommended, tseslint.configs.strictTypeChecked],
      languageOptions: {
        globals: { ...globals.browser, ...globals.node },
        parserOptions: {
          projectService: true,
          ...(tsconfigRootDir === undefined ? {} : { tsconfigRootDir }),
        },
      },
      plugins: { 'react-hooks': reactHooks, 'jsx-a11y': jsxA11y, kasl },
      rules: {
        ...reactHooks.configs.flat.recommended.rules,
        ...jsxA11y.flatConfigs.strict.rules,

        '@typescript-eslint/consistent-type-imports': [
          'error',
          { fixStyle: 'inline-type-imports' },
        ],
        '@typescript-eslint/no-unused-vars': [
          'error',
          { argsIgnorePattern: '^_', varsIgnorePattern: '^_' },
        ],
        // 숫자는 문구에 그대로 넣어도 뜻이 분명하다
        '@typescript-eslint/restrict-template-expressions': ['error', { allowNumber: true }],
        eqeqeq: ['error', 'always'],
        'no-console': ['error', { allow: ['warn', 'error'] }],

        'kasl/dialog-close-guard': 'error',
        'kasl/feature-boundaries': ['error', { featuresDir, aliases }],
        'kasl/form-leave-guard': 'error',
        'kasl/no-admin-in-public': ['error', { aliases }],
        'kasl/no-arbitrary-value': 'error',
        'kasl/no-core-internals': 'error',
        'kasl/no-focus-in-animation-frame': 'error',
        'kasl/no-hardcoded-text': 'error',
        'kasl/no-placeholder': 'error',
        'kasl/no-raw-color': 'error',
        'kasl/no-rendered-html-cast': 'error',
      },
    }),

    // 화면: 보내는 동안 버튼이 초점을 잃지 않게 한다
    {
      ...screenFiles,
      rules: { 'no-restricted-syntax': ['error', disabledWhileSubmitting] },
    },
    // 관리자 화면: 같은 규칙의 항목은 합쳐지지 않으므로 위의 것도 함께 적는다
    {
      ...adminScreenFiles,
      rules: {
        'no-restricted-syntax': [
          'error',
          disabledWhileSubmitting,
          handmadeNumberField,
          combinedDateTime,
        ],
      },
    },

    // 테스트: 문구와 색을 일부러 적어 넣고, 공개·관리자 코드를 한 파일에서 검사하며, 단언에 non-null(!)을 쓴다
    {
      files: TEST_FILES,
      ignores: ['**/test/fixtures/**'],
      rules: {
        '@typescript-eslint/no-non-null-assertion': 'off',
        'kasl/no-admin-in-public': 'off',
        'kasl/no-hardcoded-text': 'off',
        'kasl/no-raw-color': 'off',
        'kasl/no-arbitrary-value': 'off',
        // 견본 응답의 본문은 문자열로 적는다
        'kasl/no-rendered-html-cast': 'off',
      },
    },

    // E2E: OS마다 뜻이 다른 키를 직접 누르지 않는다 (코어 `packages/kasl/e2e`, 사이트 `e2e/`)
    { files: ['**/e2e/**'], rules: e2eModifierKeyRule },

    // 포맷은 Prettier가 맡는다
    prettier,
  ];
}

/**
 * KASL 사이트 프론트의 ESLint 설정. 사이트의 `eslint.config.js`는 `export default kaslSiteEslint({ tsconfigRootDir: import.meta.dirname });`
 * 한 줄이다. `kaslEslint`에 사이트 프론트의 공통 예외를 더한다:
 *
 * - 검사하지 않는 것: 빌드 결과(`dist/`), KASL Vite 플러그인이 만든 파일(`build/`), 테스트 결과, API 명세에서 만든
 *   `src/generated/site-api.ts`(`kasl-gen-api`)
 * - E2E(`e2e/`)는 화면의 글자로 요소를 찾으므로 문구를 적고, 관리자 화면도 함께 연다
 *
 * @param {Parameters<typeof kaslEslint>[0] & { ignores?: string[] }} [options]
 * @returns {import('eslint').Linter.Config[]}
 */
export function kaslSiteEslint(options = {}) {
  const { ignores = [], ...rest } = options;
  return [
    {
      ignores: [
        'dist/**',
        'build/**',
        'test-results/**',
        'playwright-report/**',
        'src/generated/site-api.ts',
        ...ignores,
      ],
    },
    ...kaslEslint(rest),
    {
      files: ['e2e/**'],
      rules: {
        'kasl/no-hardcoded-text': 'off',
        'kasl/no-admin-in-public': 'off',
        '@typescript-eslint/no-non-null-assertion': 'off',
      },
    },
  ];
}

export { kasl as kaslPlugin };
