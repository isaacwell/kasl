/** 관리자가 여러 사람에게 보내는 이메일의 미리보기, 테스트 발송, 확인 대화상자의 문구. 유출 통지와 이용·제공 내역 통지가 함께 읽는다 */
export const koMailCheck = {
  'kasl.mailPreview.title': '받는 사람이 보는 이메일',
  'kasl.mailPreview.title.language': '받는 사람이 보는 이메일({language})',
  'kasl.mailPreview.help':
    '실제로 전송되는 이메일의 제목과 본문입니다. 아래 제목과 본문 그대로 전송됩니다.',
  'kasl.mailPreview.from': '보내는 사람',
  'kasl.mailPreview.subject': '제목',
  'kasl.mailPreview.body': '본문',
  'kasl.mailPreview.loading': '미리보기를 새로 만드는 중입니다.',
  'kasl.mailPreview.failed':
    '미리보기를 만들지 못했습니다. 입력한 내용을 확인한 뒤 다시 시도해 주세요.',
  'kasl.mailPreview.retry': '미리보기 다시 만들기',
  'kasl.mailPreview.confirm': '전송되는 이메일',
  'kasl.mailTest.action': '나에게 테스트 발송',
  'kasl.mailTest.action.language': '나에게 테스트 발송({language})',
  'kasl.mailTest.help':
    '로그인한 관리자 본인의 이메일({address})로만 전송합니다. 제목 맨 앞에 "테스트 발송" 표시가 붙습니다. 통지 기록과 통지 기한에는 반영되지 않습니다.',
  'kasl.mailTest.noEmail':
    '내 계정에 확인된 이메일 주소가 없어 테스트 발송을 할 수 없습니다. 내 계정에서 이메일을 등록하고 확인해 주세요.',
  'kasl.mailTest.account': '내 계정으로 이동',
  'kasl.mailTest.unsaved': '수정한 내용을 저장한 뒤에 테스트 발송을 할 수 있습니다.',
  'kasl.mailTest.sent':
    '{address}(으)로 테스트 이메일을 보냈습니다. 몇 분 안에 오지 않으면 스팸함과 이메일 발송 설정을 확인해 주세요. 정보주체에게는 전송되지 않았습니다.',
  'kasl.mailTest.sending': '테스트 이메일을 전송하는 중입니다.',
} as const;
