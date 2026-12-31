/**
 * 신고 모듈의 문구 가운데 그 화면을 열지 않아도 쓰는 것: 저작권 보호 안내의 제목(라우트와 푸터 링크)과 의견 제출 화면의 제목(라우트).
 * 모든 방문자가 처음에 받으므로 화면 안의 문구를 여기에 두지 않는다. 나머지는 `ko.ts`에 있고 그 화면과 함께 받는다.
 */
export const koReportShell = {
  'kasl.report.copyright.title': '저작권 보호 안내',
  'kasl.report.objection.pageTitle': '조치에 대한 의견 제출',
} as const;
