/**
 * KASL 공통 stylelint 설정.
 * 접근성 규칙(초점 표시를 지우지 않는다)과 Tailwind v4 문법 허용을 담는다.
 *
 * @type {import('stylelint').Config}
 */
export default {
  extends: ['stylelint-config-standard'],
  rules: {
    // 초점 표시를 지우면 키보드 사용자가 위치를 잃는다. 모양을 바꾸려면 --focus-ring 토큰을 쓴다.
    'declaration-property-value-disallowed-list': [
      { outline: ['none', '0', '/^0[a-z%]*$/'], 'outline-style': ['none'], 'outline-width': ['0'] },
      { message: (property) => `${property}로 초점 표시를 지우지 마세요 (--focus-ring 토큰 사용)` },
    ],
    // 글자 크기는 브라우저 설정을 따르도록 rem으로 적는다.
    'declaration-property-unit-disallowed-list': [
      { 'font-size': ['px', 'pt'] },
      { message: () => '글자 크기는 rem으로 적으세요 (브라우저 글자 크기 설정을 따름)' },
    ],
    // Tailwind v4의 at-rule과 함수
    'at-rule-no-unknown': [
      true,
      {
        ignoreAtRules: [
          'theme',
          'source',
          'utility',
          'variant',
          'custom-variant',
          'plugin',
          'config',
          'reference',
          'apply',
          'slot',
        ],
      },
    ],
    // @apply 뒤에는 CSS가 모르는 유틸리티 이름이 온다
    'at-rule-prelude-no-invalid': [true, { ignoreAtRules: ['apply'] }],
    'function-no-unknown': [true, { ignoreFunctions: ['theme', '--spacing', '--alpha'] }],
    // @custom-variant 안의 &는 Tailwind가 변형을 붙일 자리이고, @utility 안의 &와 선언은 그 유틸리티 클래스의 것이다
    'nesting-selector-no-missing-scoping-root': [
      true,
      { ignoreAtRules: ['custom-variant', 'utility'] },
    ],
    'no-invalid-position-declaration': [true, { ignoreAtRules: ['utility'] }],
    'import-notation': 'string',
    // 시스템 색(Canvas, CanvasText 등)은 대문자를 섞어 쓴다.
    'value-keyword-case': ['lower', { camelCaseSvgKeywords: true, ignoreKeywords: ['/^[A-Z]/'] }],
    // 토큰 이름은 용도로 짓는다: --color-text-muted, --radius-card
    'custom-property-pattern': [
      '^[a-z][a-z0-9]*(-[a-z0-9]+)*$',
      { message: '토큰 이름은 소문자와 하이픈으로 적으세요 (예: --color-text-muted)' },
    ],
    // light-dark()를 값으로 쓰는 토큰 선언 사이의 빈 줄과 주석 위치는 강제하지 않는다.
    'custom-property-empty-line-before': null,
    'comment-empty-line-before': null,
  },
};
