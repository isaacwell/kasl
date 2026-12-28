// 관리자 코드가 링크의 토큰을 읽게 다시 내보낸다. 회원의 공개 화면(메일 링크)도 함께 쓰므로 구현은 `site/link-token.ts`에 있다
export {
  captureLinkToken,
  clearLinkToken,
  forgetLinkOpened,
  leaveReopenNotice,
  useLinkTokenGeneration,
  wasLinkOpened,
} from '../../site/link-token.ts';
