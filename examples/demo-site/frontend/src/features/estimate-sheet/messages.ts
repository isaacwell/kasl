import { type Dictionary, defineMessages } from '@isaacwell/kasl/headless';

/*
 * 견적 요청서 만들기의 문구. 받는 파일의 글은 백엔드의 기능 문구 파일(`messages/site/estimate-sheet.properties`)에 있다.
 */
export const koEstimateSheet = defineMessages({
  'site.estimate-sheet.title': '견적 요청서 만들기',
  'site.estimate-sheet.description': '적은 내용으로 견적 요청서 파일을 만들어 바로 받습니다.',
  'site.estimate-sheet.lead':
    '적은 내용으로 견적 요청서 파일을 만들어 드립니다. 받은 파일은 필요한 곳에 직접 보내시면 됩니다.',
  'site.estimate-sheet.notStored':
    '입력한 내용은 파일을 만드는 데에만 사용하고, 이 사이트에 저장하거나 담당자에게 보내지 않습니다.',
  'site.estimate-sheet.project': '프로젝트 이름',
  'site.estimate-sheet.project.required': '프로젝트 이름을 입력해 주세요.',
  'site.estimate-sheet.work': '필요한 일',
  'site.estimate-sheet.work.required': '필요한 일을 선택해 주세요.',
  'site.estimate-sheet.work.NEW_SITE': '새 웹사이트 제작',
  'site.estimate-sheet.work.RENEWAL': '기존 웹사이트 개편',
  'site.estimate-sheet.work.MAINTENANCE': '유지보수',
  'site.estimate-sheet.details': '요청 사항',
  'site.estimate-sheet.submit': '파일 만들기',
  'site.estimate-sheet.sending': '파일을 만드는 중입니다',
  'site.estimate-sheet.done':
    '{name} 파일을 만들었습니다. 브라우저의 다운로드 목록에서 확인하세요.',
});

export const enEstimateSheet: Dictionary<typeof koEstimateSheet> = {
  'site.estimate-sheet.title': 'Make a quote request',
  'site.estimate-sheet.description':
    'Turn what you write into a quote request file and download it right away.',
  'site.estimate-sheet.lead':
    'We turn what you write into a quote request file. Send the file yourself to whoever needs it.',
  'site.estimate-sheet.notStored':
    'What you enter is used only to make the file. This site does not store it or send it to its staff.',
  'site.estimate-sheet.project': 'Project name',
  'site.estimate-sheet.project.required': 'Enter a project name.',
  'site.estimate-sheet.work': 'Work needed',
  'site.estimate-sheet.work.required': 'Choose the work you need.',
  'site.estimate-sheet.work.NEW_SITE': 'New website',
  'site.estimate-sheet.work.RENEWAL': 'Website redesign',
  'site.estimate-sheet.work.MAINTENANCE': 'Maintenance',
  'site.estimate-sheet.details': 'Details',
  'site.estimate-sheet.submit': 'Make the file',
  'site.estimate-sheet.sending': 'Making the file',
  'site.estimate-sheet.done': '{name} is ready. Check the downloads in your browser.',
};
