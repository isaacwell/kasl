/**
 * 주문 모듈의 문구 가운데 그 화면을 열지 않아도 사용하는 것: 라우트의 제목과 내 정보의 주문 내역 안내.
 * 모든 방문자가 처음에 받으므로 화면 안의 문구를 여기에 두지 않는다. 나머지는 `ko.ts`에 있고 그 화면과 함께 받는다.
 */
export const koCommerceShell = {
  'kasl.commerce.list.title': '주문 내역',
  'kasl.commerce.detail.title': '주문 상세',
  'kasl.commerce.confirm.title': '주문 확인',
  'kasl.commerce.result.title': '결제 결과',
  'kasl.commerce.contract.title': '계약 내용을 적은 문서',
  'kasl.commerce.withdrawal.title': '청약철회 신청',
  'kasl.commerce.member.body':
    '주문한 상품의 결제와 공급 상태, 계약 내용을 적은 문서를 확인하고 청약철회를 신청할 수 있습니다.',
  'kasl.commerce.member.link': '주문 내역 보기',
} as const;
