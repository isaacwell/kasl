/**
 * KASL 공통 Prettier 설정.
 * IDE와 빌드가 같은 결과를 내도록 사이트와 코어가 이 파일 하나를 쓴다.
 * Tailwind 클래스는 플러그인이 정해진 순서로 정렬한다.
 *
 * @type {import('prettier').Config}
 */
export default {
  tabWidth: 2,
  useTabs: false,
  printWidth: 100,
  singleQuote: true,
  semi: true,
  trailingComma: 'all',
  plugins: ['prettier-plugin-tailwindcss'],
};
