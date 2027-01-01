import { defineMessages } from '../../i18n/dictionary.ts';

/** 물건이나 유료 서비스를 파는 사이트에만 보이는 관리자 화면의 문구: 사업자 정보, 분리 보관한 거래 기록 */
export const koSales = defineMessages({
  // 사업자 정보. 칸마다 무엇이고 어디에서 확인하는지를 칸 아래에 적는다
  'kasl.businessInfo.title': '사업자 정보',
  'kasl.businessInfo.description':
    '물건이나 유료 서비스를 판매하는 사이트는 방문자가 판매자를 알 수 있도록 아래 정보를 방문자에게 표시해야 합니다. 저장하면 모든 공개 화면 아래쪽에 바로 표시됩니다.',
  'kasl.businessInfo.description.basis.article':
    '제10조 ①, 제13조 ①, 제45조 ④ 제2호, 같은 법 시행령 제11조의4',
  'kasl.businessInfo.description.basis.summary':
    '사이버몰의 운영자는 상호와 대표자 성명, 영업소 주소, 전화번호와 전자우편주소, 사업자등록번호, 이용약관, 호스팅서비스 제공자의 상호를 소비자가 알아보기 쉽게 표시해야 합니다. 표시하지 않으면 1천만원 이하의 과태료를 받을 수 있습니다.',
  'kasl.businessInfo.state.missing':
    '방문자에게 표시할 정보 가운데 입력하지 않은 것이 있습니다. 아래 항목을 모두 입력하고 저장해 주세요.',
  'kasl.businessInfo.state.notReported':
    '사업자 정보를 표시하고 있습니다. 통신판매업 신고가 남아 있습니다. 신고를 마치면 아래 "통신판매업 신고"에서 "신고했습니다"를 선택하고 신고번호를 입력해 주세요.',
  'kasl.businessInfo.state.complete':
    '사업자 정보를 모두 입력했고, 모든 공개 화면 아래쪽에 표시하고 있습니다.',
  'kasl.businessInfo.section.seller': '판매자',
  'kasl.businessInfo.sellerName': '상호',
  'kasl.businessInfo.sellerName.none': '아직 정하지 않았습니다',
  'kasl.businessInfo.sellerName.help':
    '개인정보 처리방침에 기재하는 개인정보처리자 이름을 그대로 표시합니다. 사업자등록증의 상호와 다르면 아래 화면에서 변경합니다.',
  'kasl.businessInfo.sellerName.link': '개인정보처리자 이름 변경',
  'kasl.businessInfo.field.representative': '대표자 성명',
  'kasl.businessInfo.field.representative.help': '사업자등록증의 대표자란에서 확인합니다.',
  'kasl.businessInfo.field.address': '영업소 주소',
  'kasl.businessInfo.field.address.help':
    '사업자등록증의 사업장 소재지에서 확인합니다. 영업소가 여러 곳이면 이 사이트의 판매를 담당하는 곳을 입력합니다.',
  'kasl.businessInfo.field.complaintAddress': '소비자의 불만을 처리하는 곳의 주소',
  'kasl.businessInfo.field.complaintAddress.help':
    '구매자의 반품이나 불만을 영업소가 아닌 곳에서 받으면 그 주소를 입력합니다. 비워 두면 영업소 주소만 표시합니다.',
  'kasl.businessInfo.field.phone': '전화번호',
  'kasl.businessInfo.field.phone.help':
    '구매자가 문의할 때 거는 전화번호입니다. 사이트의 문의 양식에서 다른 연락 방법으로 안내할 수도 있습니다. 고객 문의를 받는 부서에서 확인합니다. 예: 02-0000-0000',
  'kasl.businessInfo.field.email': '전자우편주소',
  'kasl.businessInfo.field.email.help':
    '구매자가 문의를 보낼 주소입니다. 사이트의 문의 양식에서 다른 연락 방법으로 안내할 수도 있습니다. 고객 문의를 받는 부서에서 확인합니다. 예: help@example.org',
  'kasl.businessInfo.field.registrationNumber': '사업자등록번호',
  'kasl.businessInfo.field.registrationNumber.help':
    '사업자등록증에 기재된 10자리 번호입니다. 방문자가 공정거래위원회에서 판매자를 확인할 수 있도록 이 번호의 확인 화면 링크도 함께 표시합니다.',
  'kasl.businessInfo.field.hostingProvider': '호스팅서비스 제공자의 상호',
  'kasl.businessInfo.field.hostingProvider.help':
    '서버를 빌려주거나 사이트의 구축과 서버 관리를 담당하는 업체의 상호입니다. 처음 값은 사이트 개발자가 입력했습니다. 업체가 변경되었는지는 사이트 개발자나 호스팅 계약서에서 확인합니다.',
  'kasl.businessInfo.section.report': '통신판매업 신고',
  'kasl.businessInfo.field.mailOrderReport': '판매자가 통신판매업 신고를 했나요?',
  'kasl.businessInfo.field.mailOrderReport.lead':
    '인터넷으로 판매하는 사업자는 통신판매업을 신고하고, 신고번호와 신고를 받은 기관을 방문자에게 표시해야 합니다. 신고했는지는 통신판매업 신고증이나 정부24의 신청 내역에서 확인합니다.',
  'kasl.businessInfo.field.mailOrderReport.basis.article': '제12조 ①, 제13조 ① 제3호',
  'kasl.businessInfo.field.mailOrderReport.basis.summary':
    '통신판매업자는 상호, 주소, 전화번호, 전자우편주소, 인터넷도메인 이름 등을 공정거래위원회나 특별자치시장·특별자치도지사·시장·군수·구청장에게 신고하고, 표시·광고할 때 신고번호와 신고를 받은 기관을 알 수 있게 해야 합니다. 직전 연도의 통신판매 거래가 50회 미만이거나 부가가치세법의 간이과세자이면 신고하지 않아도 됩니다(통신판매업 신고 면제 기준에 대한 고시 제2조).',
  'kasl.businessInfo.report.REPORTED': '신고했습니다',
  'kasl.businessInfo.report.REPORTED.help': '신고번호와 신고를 받은 기관을 방문자에게 표시합니다.',
  'kasl.businessInfo.report.EXEMPT': '신고 면제 대상입니다',
  'kasl.businessInfo.report.EXEMPT.help':
    '직전 연도의 통신판매 거래가 50회 미만이거나 부가가치세법의 간이과세자이면 신고하지 않아도 됩니다. 거래 횟수는 이 사이트의 주문 내역에서, 과세 유형은 사업자등록증에서 확인합니다. 방문자에게는 "신고 면제 대상"이라고 표시합니다.',
  'kasl.businessInfo.report.NOT_YET': '아직 신고하지 않았습니다',
  'kasl.businessInfo.report.NOT_YET.help':
    '다른 정보는 저장하고 표시합니다. 사업장이 있는 시·군·구청이나 정부24에 신고한 뒤 신고번호를 입력해 주세요. 신고를 마칠 때까지 최고관리자의 대시보드에 할 일로 남습니다.',
  'kasl.businessInfo.field.mailOrderNumber': '통신판매업 신고번호',
  'kasl.businessInfo.field.mailOrderNumber.help':
    '통신판매업 신고증에 기재된 번호를 그대로 입력합니다. 예: 제2026-서울중구-0000호',
  'kasl.businessInfo.field.mailOrderAgency': '신고를 받은 기관',
  'kasl.businessInfo.field.mailOrderAgency.help':
    '통신판매업 신고증을 발급한 기관입니다. 예: 서울특별시 중구청',
  'kasl.businessInfo.report.change':
    '통신판매업 신고서에 기재한 내용(상호, 주소, 전화번호, 전자우편주소, 인터넷 도메인 등)이 변경되었으면 변경된 날부터 {days}일 안에 신고한 기관에 변경 신고를 해 주세요(전자상거래법 시행령 제16조 ①).',
  'kasl.businessInfo.section.safety': '구매안전서비스',
  'kasl.businessInfo.field.purchaseSafety': '판매자가 구매안전서비스에 가입했나요?',
  'kasl.businessInfo.field.purchaseSafety.lead':
    '물건을 보내기 전에 대금을 받는 판매자는 구매자가 원하면 결제대금예치나 소비자피해보상보험을 이용할 수 있게 해야 합니다. 가입했는지는 결제대행 업체의 계약서나 관리 화면, 또는 구매안전서비스 이용 확인증에서 확인합니다.',
  'kasl.businessInfo.field.purchaseSafety.basis.article': '제24조 ②·③, 제13조 ② 제10호',
  'kasl.businessInfo.field.purchaseSafety.basis.summary':
    '선지급식 통신판매의 판매자는 소비자가 구매안전서비스의 이용을 선택하면 그 계약을 맺어야 합니다. 신용카드로 대금을 받는 거래, 전송으로 공급하거나 배송을 확인할 수 없는 거래 등에는 적용되지 않습니다.',
  'kasl.businessInfo.safety.DEPOSIT': '결제대금예치에 가입했습니다',
  'kasl.businessInfo.safety.DEPOSIT.help':
    '구매자의 대금을 제3자가 맡아 두었다가 물건이 도착한 뒤 판매자에게 지급하는 서비스입니다(에스크로).',
  'kasl.businessInfo.safety.INSURANCE': '소비자피해보상보험이나 공제조합에 가입했습니다',
  'kasl.businessInfo.safety.INSURANCE.help':
    '구매자가 물건을 받지 못하면 보험회사나 은행, 공제조합이 보상하는 계약입니다.',
  'kasl.businessInfo.safety.NOT_APPLICABLE': '가입 대상이 아닙니다',
  'kasl.businessInfo.safety.NOT_APPLICABLE.help':
    '구매자에게서 신용카드로만 대금을 받는 경우입니다. 무통장 입금이나 계좌이체로도 받으면 가입 대상입니다. 구매안전서비스에 관한 내용을 방문자에게 표시하지 않습니다.',
  'kasl.businessInfo.field.purchaseSafetyProvider': '구매안전서비스 제공 사업자의 이름',
  'kasl.businessInfo.field.purchaseSafetyProvider.help':
    '구매안전서비스 이용 확인증이나 계약서에 기재된 사업자의 이름입니다.',
  'kasl.businessInfo.field.purchaseSafetyRegistration': '제공 사업자의 전자금융업 등록번호',
  'kasl.businessInfo.field.purchaseSafetyRegistration.help':
    '결제대금예치를 제공하는 사업자의 등록번호입니다. 구매안전서비스 이용 확인증이나 제공 사업자의 사이트에서 확인합니다.',
  'kasl.businessInfo.field.purchaseSafetyUrl': '가입 사실을 확인하는 웹 주소',
  'kasl.businessInfo.field.purchaseSafetyUrl.help':
    '구매자가 판매자의 가입 사실을 확인하는 화면의 주소입니다. 구매안전서비스 제공 사업자에게서 받습니다. 예: https://example.org/escrow',
  'kasl.businessInfo.save': '저장',

  // 분리 보관한 거래 기록
  'kasl.tradeRecords.title': '분리 보관한 거래 기록',
  'kasl.tradeRecords.description':
    '회원에서 탈퇴한 구매자의 거래 기록과, 가입하지 않고 주문한 구매자의 끝난 거래의 기록입니다. 법이 정한 기간 동안 다른 정보와 따로 보관하며, 구매자 본인이 자신의 거래 기록을 요청하거나 구매자와의 분쟁을 처리하는 경우에만 열람합니다.',
  'kasl.tradeRecords.description.basis.article': '제6조, 같은 법 시행령 제6조',
  'kasl.tradeRecords.description.basis.summary':
    '판매자는 표시·광고, 계약, 대금결제와 공급, 소비자의 불만 처리에 관한 기록을 정해진 기간 동안 보존하고, 소비자가 자신의 거래 기록을 열람할 수 있게 해야 합니다. 거래한 사람을 알 수 있는 정보(성명, 주소, 전자우편주소 등)는 소비자가 개인정보 이용 동의를 철회해도 거래 기록과 함께 보존할 수 있습니다. 처리가 끝났지만 법령에 따라 보존하는 기록을 다른 개인정보와 따로 보관하는 것은 개인정보 보호법 제21조 ③에 따른 것입니다.',
  'kasl.tradeRecords.search.label': '구매자나 거래 번호로 검색',
  'kasl.tradeRecords.search.help':
    '구매자의 이름, 전자우편주소, 전화번호 또는 주문 번호의 일부를 입력합니다. 구매자가 요청하면서 알려 준 내용에서 확인합니다.',
  'kasl.tradeRecords.search.tooShort': '검색할 내용을 {min}글자 이상 입력해 주세요.',
  'kasl.tradeRecords.result.title': '검색한 거래 기록',
  'kasl.tradeRecords.list.caption': '검색한 거래 기록 목록',
  'kasl.tradeRecords.list.summary': '모두 {total}건. 최근에 분리 보관한 기록부터 표시됩니다.',
  'kasl.tradeRecords.list.empty':
    '검색한 내용과 일치하는 거래 기록이 없습니다. 탈퇴하지 않은 구매자의 기록은 주문을 관리하는 화면에 있고, 보존 기간이 지난 기록은 이미 파기했습니다.',
  'kasl.tradeRecords.field.reference': '거래 번호',
  'kasl.tradeRecords.field.name': '구매자 이름',
  'kasl.tradeRecords.field.email': '구매자 전자우편주소',
  'kasl.tradeRecords.field.phone': '구매자 전화번호',
  'kasl.tradeRecords.field.address': '구매자 주소',
  'kasl.tradeRecords.field.kinds': '기록의 종류',
  'kasl.tradeRecords.field.completedOn': '거래 완료일',
  'kasl.tradeRecords.field.separatedOn': '분리 보관일',
  'kasl.tradeRecords.field.bases': '보존 기간과 근거',
  'kasl.tradeRecords.field.expiresOn': '파기 예정일',
  'kasl.tradeRecords.notCollected': '보관한 값이 없습니다',
  'kasl.tradeRecords.noName': '받지 않음',
  'kasl.tradeRecords.related.title': '거래 번호가 같은 다른 기록',
  'kasl.tradeRecords.related.description':
    '분리 보관한 뒤에 처리한 청약철회나 불만처럼 같은 거래에서 나중에 생긴 기록이 표시됩니다. 기록을 열어 구매자가 같은지 확인해 주세요.',
  'kasl.tradeRecords.related.open': '{kinds}({date} 완료) 열람',
  'kasl.tradeRecords.open': '기록 열람',
  'kasl.tradeRecords.detail.title': '거래 기록의 내용',
  'kasl.tradeRecords.close': '닫기',
  'kasl.tradeRecords.expiry':
    '파기 예정일이 되면 시스템이 이 기록을 자동으로 파기합니다. 이 화면에서는 기록을 수정하거나 삭제할 수 없습니다. 분쟁이나 수사 때문에 더 보관해야 하면 파기 예정일 전에 법적 보류를 등록해 주세요.',
  'kasl.tradeRecords.hold.link': '이 기록의 법적 보류 등록',
  'kasl.tradeRecords.held':
    '법적 보류가 등록되어 있어 파기 예정일이 지나도 이 기록을 파기하지 않습니다. 법적 보류가 끝나면 시스템이 자동으로 파기합니다.',
});
