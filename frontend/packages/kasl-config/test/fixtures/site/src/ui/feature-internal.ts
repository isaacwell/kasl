// 위반 견본: 공개 화면 부품이 기능의 내부 파일을 직접 가져온다
// eslint-disable-next-line kasl/feature-boundaries -- 위반 견본
export { aInternal } from '../features/a/internal.ts';
