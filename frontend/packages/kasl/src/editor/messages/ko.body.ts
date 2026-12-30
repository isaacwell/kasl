import { defineMessages } from '../../i18n/dictionary.ts';

/** 본문 폼 칸(`BodyField`)의 문구: 저장할 수 없는 이유, 자동 보관한 작성 내용 */
export const koEditorBody = defineMessages({
  'kasl.content.body.notReady': '본문 편집기를 아직 불러오는 중입니다. 잠시 뒤 다시 저장해 주세요.',
  'kasl.content.body.blocked':
    '본문에 수정해야 저장할 수 있는 항목이 {count}개 있습니다. 첫 항목의 위치로 이동했습니다. 본문 아래의 "저장 전 검사" 목록에서 모두 볼 수 있습니다.',
  'kasl.content.body.required': '{label} 입력란이 비어 있습니다. 내용을 입력해 주세요.',
  'kasl.content.body.error.htmlGuide': '본문에서 해당 부분을 수정한 뒤 다시 저장해 주세요.',
  'kasl.content.body.error.imageTooLong':
    '본문의 {image}번째 이미지 설명이 너무 깁니다(최대 {max}자).',
  'kasl.content.body.error.imagesGuide':
    '본문의 이미지를 선택해 설명을 확인한 뒤 다시 저장해 주세요.',
  'kasl.content.autosave.title': '저장하지 않은 작성 내용이 있습니다',
  'kasl.content.autosave.body':
    '{time}에 이 탭에 자동으로 보관한 "{label}" 입력란의 글입니다. 복구하면 지금 입력란에 있는 글을 보관한 글로 변경합니다. 이 탭을 닫거나 이 탭에서 직접 로그아웃하면 보관한 내용은 삭제됩니다. 자동으로 로그아웃되면 다시 로그인해 이어서 작성할 수 있도록 삭제하지 않습니다.',
  'kasl.content.autosave.bodyWithTitle':
    '{time}에 이 탭에 자동으로 보관한 제목과 "{label}" 입력란의 글입니다. 복구하면 지금 입력한 제목과 글을 보관한 것으로 변경합니다. 이 탭을 닫거나 이 탭에서 직접 로그아웃하면 보관한 내용은 삭제됩니다. 자동으로 로그아웃되면 다시 로그인해 이어서 작성할 수 있도록 삭제하지 않습니다.',
  'kasl.content.autosave.outdated':
    '보관한 뒤 이 글이 다시 저장되었습니다. 복구해 저장하면 먼저 저장된 내용을 덮어쓰지 않도록 알려 드립니다.',
  'kasl.content.autosave.restore': '복구',
  'kasl.content.autosave.discard': '삭제',
  'kasl.content.autosave.restored': '작성 내용을 복구했습니다. 저장해야 반영됩니다.',
  'kasl.content.autosave.discarded': '보관한 작성 내용을 삭제했습니다.',
});
