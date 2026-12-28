// 위반 견본: 공개 앱 코드가 기능의 내부 파일을 직접 가져온다
// eslint-disable-next-line kasl/feature-boundaries -- 위반 견본
export { bPublic } from '../features/b/internal.ts';
