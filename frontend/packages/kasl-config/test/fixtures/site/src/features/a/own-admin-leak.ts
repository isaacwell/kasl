// 위반 견본: 같은 기능의 공개 쪽 파일이 자기 admin/을 가져온다
// eslint-disable-next-line kasl/no-admin-in-public -- 위반 견본
export { aInternal } from './admin/index.ts';
