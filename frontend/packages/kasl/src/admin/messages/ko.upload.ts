import { defineMessages } from '../../i18n/dictionary.ts';

/** 업로드 부품(이미지 업로드, 문서 첨부) 문구(한국어). `ko.ts`가 합친다. */
export const koUpload = defineMessages({
  'kasl.upload.status.private': '비공개',
  'kasl.upload.status.usedElsewhere': '다른 글에서도 사용 중',
  'kasl.upload.error.macro':
    '매크로가 포함된 문서는 받지 않습니다. 매크로를 삭제하고 매크로 없는 형식(DOCX, XLSX, PPTX 등)으로 저장해 다시 업로드해 주세요.',

  // 문서 첨부
  'kasl.dropzone.pick': '파일 선택',
  'kasl.dropzone.help.formats': '업로드할 수 있는 형식: {formats}. 파일 하나에 {limit}까지.',
  'kasl.dropzone.help.body':
    '문서의 핵심 내용은 본문에도 입력합니다. 문서를 열 수 없는 사람도 내용을 알 수 있어야 합니다. 종이를 스캔한 PDF는 글자가 이미지로 저장되어 화면 낭독기로 읽을 수 없습니다.',
  'kasl.dropzone.help.metadata':
    '한글, 워드, PDF 같은 문서 파일의 속성에는 작성자 이름이나 회사 이름 등이 저장되어 있을 수 있고, 파일을 다운로드한 사람이 이를 볼 수 있습니다. 업로드하기 전에 파일의 속성을 확인하고, 공개하면 안 되는 내용은 삭제해 주세요. 문서에 남아 있는 수정 기록과 메모도 함께 확인해 주세요.',
  // 개인정보 노출 예방: 첨부 파일의 내용은 검사하지 않으므로 올리는 사람이 확인한다
  'kasl.dropzone.help.personalData':
    '첨부 파일에 주민등록번호, 계좌번호, 연락처 같은 개인정보가 있어도 업로드할 때 따로 알려 드리지 않습니다. 명단이나 신청서 같은 파일은 업로드하기 전에 열어서 직접 확인해 주세요.',
  'kasl.dropzone.queueLabel': '{label} 업로드 중인 파일',
  'kasl.dropzone.state.waiting': '기다리는 중',
  'kasl.dropzone.state.uploading': '업로드 중',
  'kasl.dropzone.state.done': '업로드 완료',
  'kasl.dropzone.state.failed': '업로드 실패',
  'kasl.dropzone.state.canceled': '취소함',
  'kasl.dropzone.cancel': '{name} 업로드 취소',
  'kasl.dropzone.dismiss': '{name} 안내 닫기',
  'kasl.dropzone.start': '{total}개 중 {position}번째 업로드 중: {name}',
  'kasl.dropzone.failed': '{name}: {reason}',
  'kasl.dropzone.reject.extension': '받지 않는 형식입니다. {formats} 파일만 업로드할 수 있습니다.',
  'kasl.dropzone.reject.empty': '빈 파일입니다.',
  'kasl.dropzone.idle': '업로드를 마쳤습니다. {done}개 성공, {failed}개 실패.',
  'kasl.dropzone.idleAllDone': '{done}개를 모두 업로드했습니다.',

  // 첨부 목록
  'kasl.attachment.empty': '첨부한 파일이 없습니다.',
  'kasl.attachment.remove': '{name} 제거',
  'kasl.attachment.removed': '{name}을(를) 목록에서 제거했습니다. 글을 저장하면 반영됩니다.',
});
