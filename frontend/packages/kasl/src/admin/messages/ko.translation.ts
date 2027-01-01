/** 번역 묶음("번역 만들기", 코어)과 AI 도움 표시의 관리자 화면 문구 */
export const koTranslationAdmin = {
  // AI 도움 표시. 관리자 목록·편집 화면과 공개 상세
  'kasl.aiAssist.WRITING': 'AI 작성 보조',
  'kasl.aiAssist.TRANSLATION': 'AI 번역',
  'kasl.aiAssist.clear': 'AI 표시 제거',
  'kasl.aiAssist.keep': 'AI 표시 유지',
  'kasl.aiAssist.clearing':
    '글을 저장하면 "AI 작성 보조" 표시가 삭제됩니다. AI가 만든 내용이 글에 남아 있지 않을 때만 삭제해 주세요.',

  // 번역 묶음 (코어)
  'kasl.translation.panel.title': '번역본',
  'kasl.translation.panel.description':
    '이 글의 다른 언어 번역본입니다. 번역본마다 따로 작성하고 따로 공개합니다.',
  'kasl.translation.panel.failed':
    '번역본 목록을 불러오지 못했습니다. 화면을 새로 고침한 뒤 다시 시도해 주세요.',
  'kasl.translation.panel.missing': '없음',
  'kasl.translation.panel.trashed': '휴지통에 있음',
  'kasl.translation.panel.trashed.help':
    '휴지통에 있는 글을 복구하면 이 목록에 다시 표시됩니다. 그 언어의 번역을 새로 만든 뒤에 복구하면 이 목록에 들어가지 않는 별도의 글로 복구됩니다.',
  'kasl.translation.panel.current': '(이 글)',
  'kasl.translation.panel.sameAsOriginal':
    '원문과 같은 부분이 있습니다: {parts}. 번역했는지 확인해 주세요.',
  'kasl.translation.panel.part.TITLE': '제목',
  'kasl.translation.panel.part.BODY': '본문',
  'kasl.translation.panel.part.IMAGES': '이미지 설명',
  'kasl.translation.panel.original': '원문',
  'kasl.translation.panel.create': '{language} 번역 만들기',
  'kasl.translation.new.title': '번역 만들기',
  'kasl.translation.new.description':
    '{kind}의 {language} 원문으로 다른 언어의 번역본을 만듭니다. 저장하면 임시 저장 글이 되고, 해당 글의 편집 화면에서 공개합니다.',
  'kasl.translation.new.original': '원문 보기 ({language})',
  'kasl.translation.new.field.locale': '번역할 언어',
  'kasl.translation.new.field.locale.help':
    '아직 번역본이 없는 언어만 선택할 수 있습니다. 같은 글의 번역본은 언어별로 하나씩 묶여 있으므로 만든 뒤에는 언어를 변경할 수 없습니다.',
  'kasl.translation.new.field.title': '제목',
  'kasl.translation.new.field.body': '본문',
  'kasl.translation.new.field.body.help':
    '원문으로 채워져 있습니다. 번역할 언어로 수정합니다. 이미지의 대체 텍스트도 해당 언어로 다시 작성해야 합니다.',
  'kasl.translation.new.save': '번역 글 만들기',
  'kasl.translation.new.error.locale': '번역할 언어를 선택해 주세요.',
  'kasl.translation.new.error.title': '제목을 입력해 주세요.',
  'kasl.translation.new.created':
    '{language} 번역을 임시 저장 글로 만들었습니다. 내용을 확인한 뒤 아래에서 공개해 주세요.',
  'kasl.translation.new.aiApplied':
    'AI 번역 초안을 폼에 입력했습니다. 내용을 확인하고 수정한 뒤 저장해 주세요. 저장한 글은 "AI 번역"으로 기록됩니다. 공개 화면에 "AI 번역"을 표시할지는 사이트를 만들 때 정합니다.',
  'kasl.translation.new.complete.title': '만들 번역본이 없습니다',
  'kasl.translation.new.complete.body':
    '이 글은 사이트의 모든 언어로 이미 있습니다. 편집 화면의 "번역본"에서 각 번역본을 열 수 있습니다.',
  'kasl.translation.new.forbidden.title': '번역을 만들 수 없습니다',
  'kasl.translation.new.forbidden.body':
    '이 종류의 글을 만들 권한이 없습니다. 최고관리자에게 권한을 확인해 달라고 요청해 주세요.',
  'kasl.translation.new.missing': '원문을 찾을 수 없습니다',
  'kasl.translation.new.missingBody':
    '글이 삭제되었거나 번역 만들기를 지원하지 않는 종류입니다. 목록으로 돌아가 다시 시도해 주세요.',
} as const;
