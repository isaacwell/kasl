import { defineMessages } from '../../i18n/dictionary.ts';

/** 본문 에디터 문구(한국어). `ko.ts`가 합친다. */
export const koEditor = defineMessages({
  // 대화상자의 취소 버튼. 관리자 화면의 확인 대화상자도 함께 쓴다
  'kasl.confirm.cancel': '취소',
  'kasl.editor.loading': '본문 편집기를 불러오는 중입니다.',
  'kasl.editor.region': '{label} 편집기',
  'kasl.editor.toolbar': '{label} 서식 도구',
  'kasl.editor.enterHelp':
    '편집 영역입니다. 도구 모음은 Alt+F10, 나가려면 Esc 뒤 Tab, 현재 서식 읽기는 Alt+F9, 단축키 도움말은 Alt+0입니다.',
  'kasl.editor.escapeArmed': 'Tab을 누르면 편집 영역 밖으로 나갑니다.',
  'kasl.editor.help.short':
    'Alt+F10: 도구 모음(Esc로 돌아옴). Esc 뒤 Tab: 편집 영역 나가기. Alt+F9: 현재 서식 읽기. Alt+0: 단축키 도움말.',

  // 도구 모음. 묶음 이름은 화면에 글자로 보이고 묶음(group)의 이름이 된다
  'kasl.editor.group.format': '서식',
  'kasl.editor.group.insert': '삽입',
  'kasl.editor.group.table': '표',
  'kasl.editor.group.edit': '편집',
  'kasl.editor.tool.bold': '굵게',
  'kasl.editor.tool.italic': '기울임',
  'kasl.editor.tool.color': '글자 색',
  'kasl.editor.tool.lang': '다른 언어 표시',
  'kasl.editor.tool.blockType': '문단 모양',
  'kasl.editor.tool.blockType.help':
    '본문이나 제목 단계를 선택합니다. 대제목은 글 제목의 바로 아래 단계이고, 중제목과 소제목이 차례로 그 아래 단계입니다. 단축키는 Ctrl+Alt+0(본문), Ctrl+Alt+2·3·4(대제목·중제목·소제목)입니다. 목록은 Enter, Space, Alt+아래 화살표로 엽니다.',
  'kasl.editor.blockType.mixed': '여러 모양',
  'kasl.editor.blockType.none': '해당 없음',
  'kasl.editor.tool.paragraph': '본문',
  // 본문의 제목 단계 h2~h4의 이름. h1은 글 제목이다 (용어집)
  'kasl.editor.heading.2': '대제목',
  'kasl.editor.heading.3': '중제목',
  'kasl.editor.heading.4': '소제목',
  'kasl.editor.tool.bulletList': '글머리 기호',
  'kasl.editor.tool.orderedList': '번호 매기기',
  'kasl.editor.tool.quote': '인용',
  'kasl.editor.tool.link': '링크',
  'kasl.editor.tool.image': '이미지',
  'kasl.editor.tool.table': '표 추가',
  'kasl.editor.tool.video': '동영상',
  'kasl.editor.tool.rule': '구분선',
  'kasl.editor.tool.tableTitle': '표 제목 편집',
  'kasl.editor.tool.rowAdd': '아래에 행 추가',
  'kasl.editor.tool.rowDelete': '행 삭제',
  'kasl.editor.tool.columnAdd': '오른쪽에 열 추가',
  'kasl.editor.tool.columnDelete': '열 삭제',
  'kasl.editor.tool.mergeRight': '오른쪽 셀과 병합',
  'kasl.editor.tool.mergeDown': '아래 셀과 병합',
  'kasl.editor.tool.mergeSelected': '선택한 셀 병합',
  'kasl.editor.tool.split': '셀 나누기',
  'kasl.editor.tool.headerRow': '첫 행을 제목 행으로',
  'kasl.editor.tool.headerColumn': '첫 열을 제목 열로',
  'kasl.editor.tool.tableDelete': '표 삭제',
  'kasl.editor.tool.undo': '실행 취소',
  'kasl.editor.tool.redo': '다시 실행',
  'kasl.editor.tool.readFormat': '현재 서식 읽기',
  // 현재 서식 읽기의 결과를 도구 모음 아래에 보이는 상자
  'kasl.editor.readout.label': '현재 서식',
  'kasl.editor.readout.close': '닫기',
  'kasl.editor.readout.closeNamed': '현재 서식 닫기',
  'kasl.editor.tool.help': '단축키 도움말',
  'kasl.editor.disabled.announce': '{name}: 지금은 사용할 수 없습니다. {reason}',
  'kasl.editor.disabled.outsideTable': '표 안에서만 사용할 수 있습니다.',
  'kasl.editor.disabled.insideTable': '표 안에는 표를 추가할 수 없습니다.',
  'kasl.editor.disabled.selectText': '색을 입힐 글자를 먼저 선택해 주세요.',
  'kasl.editor.disabled.noVideoProviders': '추가할 수 있는 동영상 출처가 설정되어 있지 않습니다.',
  'kasl.editor.disabled.noRight': '오른쪽에 병합할 셀이 없습니다.',
  'kasl.editor.disabled.noDown': '아래에 병합할 셀이 없습니다.',
  'kasl.editor.disabled.selectCells': 'Shift+화살표로 셀을 두 개 이상 선택해 주세요.',
  'kasl.editor.disabled.notMerged': '병합된 셀이 아닙니다.',
  'kasl.editor.disabled.noUndo': '되돌릴 작업이 없습니다.',
  'kasl.editor.disabled.noRedo': '다시 실행할 작업이 없습니다.',

  // 변화 알림
  'kasl.editor.bold.on': '굵게 적용',
  'kasl.editor.bold.off': '굵게 해제',
  'kasl.editor.italic.on': '기울임 적용',
  'kasl.editor.italic.off': '기울임 해제',
  'kasl.editor.rule.inserted': '구분선을 추가했습니다.',
  'kasl.editor.undo.done': '실행 취소',
  'kasl.editor.redo.done': '다시 실행',

  // 현재 서식 읽기
  'kasl.editor.format.paragraph': '본문 문단',
  'kasl.editor.format.bulletItem': '글머리 기호 항목',
  'kasl.editor.format.orderedItem': '번호 매기기 항목',
  'kasl.editor.format.listDepth': '{depth}단계',
  'kasl.editor.format.quote': '인용',
  'kasl.editor.format.image': '이미지',
  'kasl.editor.format.video': '동영상',
  'kasl.editor.format.missingImage': '이미지가 있던 자리',
  'kasl.editor.format.rule': '구분선',
  'kasl.editor.format.bold': '굵게',
  'kasl.editor.format.italic': '기울임',
  'kasl.editor.format.plain': '글자 서식 없음',
  'kasl.editor.format.color': '글자 색 {color}',
  'kasl.editor.format.lang': '언어 {name}',
  'kasl.editor.format.blockLang': '문단 언어 {name}',
  'kasl.editor.format.link': '링크 {href}',
  'kasl.editor.format.linkNewWindow': '링크 {href}, 새 창으로 열림',
  'kasl.editor.format.table': '표 "{title}" {position}',
  'kasl.editor.format.headerCell': '제목 셀',

  // 색 이름
  'kasl.editor.color.black': '검정',
  'kasl.editor.color.white': '흰색',
  'kasl.editor.color.gray': '회색',
  'kasl.editor.color.red': '빨강',
  'kasl.editor.color.orange': '주황',
  'kasl.editor.color.brown': '갈색',
  'kasl.editor.color.yellow': '노랑',
  'kasl.editor.color.green': '초록',
  'kasl.editor.color.cyan': '청록',
  'kasl.editor.color.blue': '파랑',
  'kasl.editor.color.purple': '보라',
  'kasl.editor.color.pink': '분홍',
  'kasl.editor.color.dark': '어두운 {name}',
  'kasl.editor.color.light': '밝은 {name}',

  // 대화상자 공통
  'kasl.editor.dialog.apply': '적용',
  'kasl.editor.dialog.discard.body':
    '적용하지 않은 내용이 있습니다. 닫으면 입력한 내용이 사라집니다.',
  'kasl.editor.dialog.discard.keep': '계속 입력',
  'kasl.editor.dialog.discard.confirm': '적용하지 않고 닫기',
  'kasl.editor.dialog.insert': '추가',

  // 글자 색
  'kasl.editor.color.title': '글자 색',
  'kasl.editor.color.notOnlyColor':
    '색을 구별하기 어려운 사람이나 화면 낭독기 사용자는 색만으로는 뜻을 알 수 없습니다. 중요한 내용은 글로도 작성해 주세요.',
  'kasl.editor.color.valueLabel': '색상 값',
  'kasl.editor.color.valueHelp': '#rrggbb 형식으로 입력합니다. 예: {example}',
  'kasl.editor.color.pickerLabel': '색 선택기',
  'kasl.editor.color.ok': '통과',
  'kasl.editor.color.notOk': '적용 불가',
  'kasl.editor.color.formatInvalid': '색상 값은 #rrggbb 형식이어야 합니다. 예: {example}',
  'kasl.editor.color.passes':
    '본문 배경과의 대비 {ratio}:1, 기준 {need}:1을 넘습니다. 어두운 테마에서는 {dark}로 표시됩니다.',
  'kasl.editor.color.fails':
    '본문 배경과의 대비 {ratio}:1, 기준 {need}:1에 못 미쳐 적용할 수 없습니다. 더 어두운 색을 선택해 주세요.',
  'kasl.editor.color.selectFirst': '색을 입힐 글자를 먼저 선택해 주세요.',
  'kasl.editor.color.applied': '글자 색 {color}을 적용했습니다. 대비 {ratio}:1.',
  'kasl.editor.color.remove': '색 제거',
  'kasl.editor.color.removed': '글자 색을 제거했습니다.',
  'kasl.editor.color.sampleLight': '밝은 테마 가나다 Abc',
  'kasl.editor.color.sampleDark': '어두운 테마 가나다 Abc',

  // 언어 표시
  'kasl.editor.lang.title': '다른 언어 표시',
  'kasl.editor.lang.description':
    '본문과 다른 언어로 작성한 부분을 표시하면 화면 낭독기가 그 언어의 발음으로 읽습니다.',
  'kasl.editor.lang.scopeLabel': '범위',
  'kasl.editor.lang.scopeInline': '선택한 글자만',
  'kasl.editor.lang.scopeInlineDisabled': '글자를 선택한 뒤에 사용할 수 있습니다.',
  'kasl.editor.lang.scopeBlock': '문단(또는 제목) 전체',
  'kasl.editor.lang.languageLabel': '언어',
  'kasl.editor.lang.clear': '지정 해제',
  'kasl.editor.lang.appliedInline': '선택한 글자의 언어를 {name}({code})로 표시했습니다.',
  'kasl.editor.lang.appliedBlock': '문단의 언어를 {name}({code})로 표시했습니다.',
  'kasl.editor.lang.removed': '언어 표시를 해제했습니다.',
  'kasl.editor.lang.en': '영어',
  'kasl.editor.lang.ja': '일본어',
  'kasl.editor.lang.zh': '중국어',
  'kasl.editor.lang.fr': '프랑스어',
  'kasl.editor.lang.de': '독일어',
  'kasl.editor.lang.es': '스페인어',
  'kasl.editor.lang.ko': '한국어',

  // 링크
  'kasl.editor.link.title': '링크',
  'kasl.editor.link.selected': '선택한 글자: "{text}"',
  'kasl.editor.link.textLabel': '링크 문구',
  'kasl.editor.link.textHelp':
    '어디로 가는지 알 수 있게 입력합니다. "여기", "더보기"만으로는 알 수 없습니다. 예: 2026년 장학생 모집 공고 보기',
  'kasl.editor.link.textRequired': '링크 문구를 입력해 주세요.',
  'kasl.editor.link.hrefLabel': '주소',
  'kasl.editor.link.hrefHelp':
    'https://, http://, mailto:, tel: 또는 /로 시작합니다. 주소에는 공백을 입력할 수 없습니다.',
  'kasl.editor.link.hrefInvalid':
    '주소는 https://, http://, mailto:, tel: 또는 /로 시작해야 하고 공백을 입력할 수 없습니다. 다시 확인해 주세요.',
  'kasl.editor.link.newWindowLabel': '새 창으로 열기',
  'kasl.editor.link.newWindowHelp': '공개 화면에 "새 창" 표시가 자동으로 붙습니다.',
  'kasl.editor.link.applied': '링크를 적용했습니다.',
  'kasl.editor.link.appliedNewWindow': '링크를 적용했습니다. 새 창으로 열립니다.',
  'kasl.editor.link.remove': '링크 제거',
  'kasl.editor.link.removed': '링크를 제거했습니다.',

  // 표
  'kasl.editor.table.untitled': '제목 없음',
  'kasl.editor.table.titleMissing':
    '표 제목 없음 (입력해야 저장할 수 있습니다. 표 안에서 Alt+Enter)',
  'kasl.editor.table.insertTitle': '표 추가',
  'kasl.editor.table.editTitle': '표 제목·요약 편집',
  'kasl.editor.table.titleLabel': '표 제목',
  'kasl.editor.table.titleHelp': '무엇에 대한 표인지 입력합니다. 예: 분기별 예산',
  'kasl.editor.table.titleHelp.advice':
    '무엇에 대한 표인지 입력합니다. 화면 낭독기로 글을 듣는 사람이 표를 찾을 때 도움이 됩니다. 예: 분기별 예산',
  'kasl.editor.table.summaryLabel': '표 요약',
  'kasl.editor.table.summaryHelp':
    '선택 사항입니다. 표의 구조나 읽는 방법을 입력합니다. 제목과 같은 글은 작성하지 않습니다.',
  'kasl.unit.rows': '행',
  'kasl.unit.columns': '열',
  'kasl.editor.table.rowsLabel': '행 수 (제목 행 포함)',
  'kasl.editor.table.columnsLabel': '열 수',
  'kasl.editor.table.titleRequired': '표 제목을 입력해 주세요.',
  'kasl.editor.table.summarySame':
    '표 제목과 요약이 같습니다. 요약에는 표의 구조나 읽는 방법을 작성하거나 비워 주세요.',
  'kasl.editor.table.sizeInvalid':
    '행은 2~{maxRows}, 열은 1~{maxColumns} 사이의 숫자로 입력해 주세요.',
  'kasl.editor.table.inserted':
    '표를 추가했습니다. {rows}행 {columns}열, 첫 행은 제목 행입니다. 커서는 첫 셀에 있습니다.',
  'kasl.editor.table.updated': '표 제목을 수정했습니다.',
  'kasl.editor.table.position': '{row}행 {column}열 (전체 {rows}행 {columns}열)',
  'kasl.editor.table.positionMerged':
    '{row}행 {column}열부터 {toRow}행 {toColumn}열까지 (전체 {rows}행 {columns}열)',
  'kasl.editor.table.rowAddedByTab': '마지막 셀이라 새 행을 추가했습니다.',
  'kasl.editor.table.rowAdded': '행을 추가했습니다.',
  'kasl.editor.table.rowDeleted': '행을 삭제했습니다.',
  'kasl.editor.table.columnAdded': '열을 추가했습니다.',
  'kasl.editor.table.columnDeleted': '열을 삭제했습니다.',
  'kasl.editor.table.mergedRight': '오른쪽 셀과 병합했습니다.',
  'kasl.editor.table.mergedDown': '아래 셀과 병합했습니다.',
  'kasl.editor.table.mergedSelected': '선택한 셀을 병합했습니다.',
  'kasl.editor.table.split': '셀을 나눴습니다.',
  'kasl.editor.table.headerRowToggled': '첫 행의 제목 셀 여부를 변경했습니다.',
  'kasl.editor.table.headerColumnToggled': '첫 열의 제목 셀 여부를 변경했습니다.',
  'kasl.editor.table.deleted': '표를 삭제했습니다.',

  // 이미지
  'kasl.editor.image.insertTitle': '이미지 추가',
  'kasl.editor.image.editTitle': '이미지 설명 편집',
  'kasl.editor.image.fileLabel': '이미지 파일',
  'kasl.editor.image.fileName': '파일: {name}',
  'kasl.editor.image.fileRequired': '이미지 파일을 먼저 업로드해 주세요.',
  'kasl.editor.image.replacePrefilled':
    '붙여 넣은 원본의 설명("{alt}")을 대체 텍스트에 미리 채웠습니다. 이미지를 업로드한 뒤 맞는지 확인하고, 수정하거나 다른 설명 상태를 선택해 주세요.',
  'kasl.editor.image.inserted': '이미지를 추가했습니다.',
  'kasl.editor.image.updated': '이미지 설명을 수정했습니다.',
  'kasl.editor.image.edit': '이미지 설명 편집',
  'kasl.editor.image.alt': '이미지, {description}',
  'kasl.editor.image.described': '설명: {alt}',
  'kasl.editor.image.decorative': '장식용 이미지',
  'kasl.editor.image.requested': '설명 요청됨 (공개할 수 없음)',
  'kasl.editor.image.noDescription': '설명 없음 (저장할 수 없음)',
  'kasl.editor.image.hasLongDescription': '이미지 내용 글 있음',
  'kasl.editor.image.loadFailed': '이미지를 불러오지 못했습니다. 잠시 뒤 다시 시도합니다.',
  'kasl.editor.image.selected': '이미지 선택됨. {description}. Enter를 누르면 설명을 수정합니다.',
  'kasl.editor.missingImage.text':
    '붙여 넣지 못한 이미지가 있던 자리입니다. 선택하고 Enter를 누르면 이미지를 업로드해 교체합니다. 필요 없으면 삭제해 주세요.',
  'kasl.editor.missingImage.textWithAlt':
    '붙여 넣지 못한 이미지가 있던 자리입니다(원본 설명: {alt}). 선택하고 Enter를 누르면 이미지를 업로드해 교체합니다. 필요 없으면 삭제해 주세요.',
  'kasl.editor.missingImage.copying':
    '다른 글에서 복사한 이미지입니다. 이 글에 사용할 사본을 만드는 중입니다. 끝나면 이 자리에 이미지가 들어갑니다.',
  'kasl.editor.missingImage.copyFailed':
    '다른 글에서 복사한 이미지지만 이 글에 사용할 사본을 만들 수 없었습니다(공개 중이 아니거나, 열람 권한이 없거나, 신고·격리 중인 이미지는 복사하지 않습니다). 선택하고 Enter를 누르면 이미지를 업로드해 교체합니다. 필요 없으면 삭제해 주세요.',
  'kasl.editor.missingImage.originalAlt': '(원본 설명: {alt})',
  'kasl.editor.missingImage.selected':
    '이미지가 있던 자리 선택됨. Enter를 누르면 이미지를 업로드해 교체합니다. 필요 없으면 Delete로 삭제합니다.',

  // 동영상
  'kasl.editor.video.insertTitle': '동영상 추가',
  'kasl.editor.video.editTitle': '동영상 정보 편집',
  'kasl.editor.video.providerLabel': '동영상 출처',
  'kasl.editor.video.idLabel': '동영상 주소 또는 id',
  'kasl.editor.video.idHelp':
    '동영상 보기 화면의 주소를 붙여 넣거나 id만 입력합니다. 진행 중인 실시간 방송은 추가할 수 없습니다. 끝난 뒤 다시보기 주소로 추가합니다.',
  'kasl.editor.video.idInvalid': '동영상 주소나 id를 알아볼 수 없습니다. 다시 확인해 주세요.',
  // 제목: iframe의 제목이 된다
  'kasl.editor.video.titleLabel': '동영상 제목',
  'kasl.editor.video.titleHelp': '화면 낭독기는 이 이름으로 동영상을 찾습니다.',
  'kasl.editor.video.titleRequired': '동영상 제목을 입력해 주세요.',
  'kasl.editor.video.titleTooLong': '제목은 200자까지 입력할 수 있습니다.',
  // 소리 (WCAG 1.2.1·1.2.2)
  'kasl.editor.video.soundLabel': '소리',
  'kasl.editor.video.soundHelp': '소리를 듣지 못하는 사람도 내용을 알 수 있어야 합니다.',
  'kasl.editor.video.sound.speech': '말소리가 있음',
  'kasl.editor.video.sound.music': '음악·효과음만 있음',
  'kasl.editor.video.sound.musicHelp':
    '공개 화면에 "이 영상의 소리는 배경 음악뿐입니다"를 함께 표시합니다.',
  'kasl.editor.video.sound.none': '소리 없음',
  'kasl.editor.video.soundRequired': '소리를 선택해 주세요.',
  'kasl.editor.video.captionsLabel': '동영상에 자막이 들어 있음을 확인했습니다',
  'kasl.editor.video.captionsHelp': '말소리가 있는 동영상은 자막이 있어야 추가할 수 있습니다.',
  'kasl.editor.video.captionsHelp.advice':
    '자막이 있으면 소리를 듣지 못하는 사람도 말소리의 내용을 알 수 있습니다. 자막이 없어도 동영상을 추가할 수 있습니다.',
  'kasl.editor.video.captionsHelp.more':
    '자동 생성 자막은 검토·보정한 뒤에 체크합니다. 대본만으로는 자막을 대신할 수 없습니다.',
  'kasl.editor.video.captionsRequired':
    '자막이 있는지 확인해 체크해 주세요. 자막이 없으면 자막을 단 뒤에 추가해 주세요.',
  // 화면 해설 (WCAG 1.2.5): "해설 없음" 출구 없이 하나를 고른다
  'kasl.editor.video.descriptionLabel': '화면 해설',
  'kasl.editor.video.descriptionHelp':
    '화면을 보지 못하는 사람도 화면에만 표시되는 정보를 알 수 있어야 합니다.',
  'kasl.editor.video.description.noneNeeded': '해설 필요 없음(중요한 정보가 모두 소리로 전해짐)',
  'kasl.editor.video.description.noneNeededHelp':
    '화면을 보지 않고 소리만 들어 봅니다. 다음이 하나라도 화면에만 표시되면 이것이 아닙니다: 말하는 사람의 이름·소속, 전화번호·날짜·장소·주소, 표·그래프, 말없이 보여 주는 동작·시연.',
  'kasl.editor.video.description.talkingHead':
    '처음부터 끝까지 한 사람만 나와 같은 배경 앞에서 말함(자료 화면·장면 전환·다른 화자 없음)',
  'kasl.editor.video.description.talkingHeadHelp':
    '두 사람 이상이 나오고 이름이 화면에만 표시되면 "해설이 소리에 들어 있음" 또는 "화면 해설판 따로 있음"을 선택합니다. 대본에 말하는 사람과 장소를 입력합니다.',
  'kasl.editor.video.description.inAudio': '해설이 소리에 들어 있음',
  'kasl.editor.video.description.inAudioHelp':
    '촬영·편집할 때 화면의 글자와 동작을 말로 함께 읽어 주었으면 이것을 선택합니다. 새로 찍을 영상은 이렇게 만들면 따로 해설판이 필요 없습니다.',
  'kasl.editor.video.description.separate': '화면 해설판 따로 있음',
  'kasl.editor.video.description.separateHelp':
    '말이 없는 틈에 화면 설명을 녹음해 추가한 영상을 따로 업로드한 뒤 그 주소를 입력합니다.',
  'kasl.editor.video.descriptionRequired': '화면 해설 항목 중 하나를 선택해 주세요.',
  'kasl.editor.video.describedLabel': '화면 해설판 주소 또는 id',
  'kasl.editor.video.describedHelp':
    '허용된 동영상 출처에 업로드한 해설판의 주소를 붙여 넣습니다. 공개 화면에 해설판으로 가는 링크가 생깁니다.',
  'kasl.editor.video.describedInvalid':
    '화면 해설판의 주소나 id를 알아볼 수 없습니다. 추가할 수 있는 출처의 주소인지 확인해 주세요.',
  'kasl.editor.video.describedSame':
    '해설판이 본 동영상과 같습니다. 해설이 소리에 들어 있으면 "해설이 소리에 들어 있음"을 선택해 주세요.',
  'kasl.editor.video.describedCaptionsLabel': '해설판에도 자막이 들어 있음을 확인했습니다',
  'kasl.editor.video.describedCaptionsRequired': '해설판에도 자막이 있는지 확인해 체크해 주세요.',
  'kasl.editor.video.transcriptLabel': '대본',
  'kasl.editor.video.transcriptHelp':
    '동영상 아래에 표시됩니다. 대사와 말하는 사람, 효과음·음악, 화면에만 표시되는 내용을 모두 입력합니다.',
  'kasl.editor.video.transcriptHelp.more':
    '소리가 없거나 음악·효과음만 있는 동영상은 화면의 내용을 설명합니다. 한 사람만 말하는 동영상은 말하는 사람과 장소를 입력합니다.',
  'kasl.editor.video.transcriptRequired':
    '대본을 입력해 주세요. 말소리가 없거나 한 사람만 말하는 동영상은 대본이 있어야 합니다.',
  'kasl.editor.video.inserted': '동영상을 추가했습니다.',
  'kasl.editor.video.updated': '동영상 정보를 수정했습니다.',
  'kasl.editor.video.edit': '동영상 정보 편집',
  'kasl.editor.video.summary': '동영상({title}, {provider} {id}): {sound}, {transcript}',
  'kasl.editor.video.summaryProblem': '{summary}. 수정할 것이 있습니다',
  'kasl.editor.video.untitled': '제목 없음',
  'kasl.editor.video.state.speech': '말소리·자막 있음',
  'kasl.editor.video.state.speechNoCaptions': '말소리 있음, 자막 확인 안 함',
  'kasl.editor.video.state.music': '음악·효과음만',
  'kasl.editor.video.state.none': '소리 없음',
  'kasl.editor.video.state.noSound': '소리 선택 안 함',
  'kasl.editor.video.transcriptYes': '대본 있음',
  'kasl.editor.video.transcriptNo': '대본 없음',
  'kasl.editor.video.selected': '동영상 선택됨. {description}. Enter를 누르면 정보를 수정합니다.',

  // 붙여넣기
  'kasl.editor.paste.heading': '마지막 붙여넣기 결과',
  'kasl.editor.paste.close': '닫기',
  'kasl.editor.paste.closeNamed': '마지막 붙여넣기 결과 닫기',
  'kasl.editor.paste.done': '붙여 넣었습니다.',
  'kasl.editor.paste.doneFrom': '{source}에서 복사한 내용을 붙여 넣었습니다.',
  'kasl.editor.paste.source.word': '워드',
  'kasl.editor.paste.source.wordOnline': '워드(웹)',
  'kasl.editor.paste.source.excel': '엑셀',
  'kasl.editor.paste.source.hwp': '한글',
  'kasl.editor.paste.source.gdocs': '구글 문서',
  'kasl.editor.paste.source.gsheets': '구글 시트',
  'kasl.editor.paste.tsvTables': '탭으로 나뉜 줄을 표 {count}개로 추가했습니다.',
  'kasl.editor.paste.tablesNeedTitle':
    '표 {count}개에 제목이 필요합니다. 표 안에서 Alt+Enter로 입력해 주세요.',
  'kasl.editor.paste.captionsAdopted':
    '표 {count}개는 바로 옆의 캡션 문단을 표 제목으로 사용했습니다.',
  'kasl.editor.paste.headerRowsSet':
    '표 {count}개의 첫 행을 제목 행으로 지정했습니다. 제목 행이 아니면 해제해 주세요.',
  'kasl.editor.paste.nestedTables': '표 안의 표 {count}개는 풀어서 글자로 추가했습니다.',
  'kasl.editor.paste.singleCellTables': '셀이 하나뿐인 표 {count}개는 문단으로 추가했습니다.',
  'kasl.editor.paste.imagesDropped':
    '이미지 {count}개는 붙여 넣지 못했습니다. 해당 위치에 표시를 남겼으니 이미지를 업로드해 교체해 주세요.',
  'kasl.editor.paste.imagesOmitted':
    '이미지 {count}개는 추가하지 않았습니다. 이 본문에는 이미지를 포함할 수 없습니다.',
  'kasl.editor.paste.imagesToCopy':
    '다른 글의 이미지 {count}개는 이 글에 사용할 사본을 만들고 있습니다. 끝나면 다시 알려 드립니다.',
  'kasl.editor.paste.copyDone':
    '다른 글의 이미지 {count}개를 이 글의 사본으로 추가했습니다. 원본과 따로 관리되니 설명이 이 글에 맞는지 확인해 주세요.',
  'kasl.editor.paste.copyFailed':
    '다른 글의 이미지 {count}개는 사본을 만들 수 없어 자리 표시로 남겼습니다. 이미지를 업로드해 교체해 주세요.',
  'kasl.editor.paste.copyTooMany':
    '한 번에 {max}개까지만 사본을 만듭니다. 나머지 {count}개는 자리 표시로 남겼으니 나눠서 다시 붙여 넣거나 이미지를 업로드해 교체해 주세요.',
  'kasl.editor.paste.copyError':
    '이미지 사본을 만들지 못했습니다. 잠시 뒤 다시 붙여 넣거나 자리 표시에서 이미지를 업로드해 교체해 주세요.',
  'kasl.editor.paste.colorsDropped': '대비가 낮은 글자 색 {count}곳을 제거했습니다.',
  'kasl.editor.paste.headingMove': '제목 {from} → {to}',
  'kasl.editor.paste.headingsMapped': '제목 단계를 맞췄습니다: {list}.',
  'kasl.editor.paste.headingsMerged': '단계가 많아 일부가 소제목으로 합쳐졌습니다.',
  'kasl.editor.paste.fakeHeadings':
    '제목처럼 보이는 굵은 문단 {count}개는 문단으로 추가했습니다. 제목이면 문단 모양에서 제목 단계를 선택해 주세요.',
  'kasl.editor.paste.listsTypeUnknown':
    '목록 {count}개는 번호 형식을 알 수 없어 글머리 기호 목록으로 추가했습니다.',
  'kasl.editor.paste.listsRenumbered':
    '목록 {count}개는 번호 모양(가나다, ①, a 등)이 1, 2, 3으로 변경되었습니다. 본문에 "나.항"처럼 번호로 가리킨 곳이 있으면 확인해 주세요.',
  'kasl.editor.paste.linksUnwrapped': '사용할 수 없는 링크 {count}개는 글자만 남겼습니다.',
  'kasl.editor.paste.supSub': '위·아래 첨자 {count}곳은 일반 글자가 되었습니다.',
  'kasl.editor.paste.imageFiles':
    '클립보드의 이미지 파일 {count}개 중 첫 번째를 업로드합니다. 업로드한 뒤 설명을 입력해 주세요.',
  'kasl.editor.drop.heading': '마지막으로 끌어 놓은 결과',
  'kasl.editor.drop.closeNamed': '마지막으로 끌어 놓은 결과 닫기',
  'kasl.editor.drop.imageFiles':
    '끌어 놓은 이미지 파일 {count}개 중 첫 번째를 업로드합니다. 업로드한 뒤 설명을 입력해 주세요.',
  'kasl.editor.drop.filesRefused':
    '이미지가 아닌 파일 {count}개는 추가하지 않았습니다. 본문에는 이미지 파일만 끌어 놓을 수 있습니다.',
  'kasl.editor.drop.noFiles':
    '파일 {count}개는 추가하지 않았습니다. 이 본문에는 파일을 포함할 수 없습니다.',

  // 저장 전 검사
  'kasl.editor.issues.heading.none': '저장 전 검사: 문제가 없습니다',
  'kasl.editor.issues.heading.empty': '저장 전 검사: 내용을 입력하면 검사합니다',
  'kasl.editor.issues.heading.errors': '저장 전 검사: 수정해야 저장되는 항목 {errors}건',
  'kasl.editor.issues.heading.warnings': '저장 전 검사: 확인하면 좋은 항목 {warnings}건',
  'kasl.editor.issues.heading.both':
    '저장 전 검사: 수정해야 저장되는 항목 {errors}건, 확인하면 좋은 항목 {warnings}건',
  'kasl.editor.issues.error': '오류(저장 불가)',
  'kasl.editor.issues.warning': '경고',
  'kasl.editor.issues.goTo': '해당 위치로 이동',
  'kasl.editor.issues.goToNamed': '해당 위치로 이동: {message}',
  'kasl.editor.issues.moved': '본문의 해당 위치로 이동했습니다. {where}',
  // 저장 전 검사의 (?) 도움말과 직접 확인할 내용
  'kasl.editor.issues.subject': '저장 전 검사',
  'kasl.editor.manual.summary': '웹 접근성을 위해 직접 확인할 내용 ({count}가지)',
  'kasl.editor.manual.intro':
    '자동 검사로 웹 접근성 문제를 모두 찾지는 못합니다. 저장하기 전에 "웹 접근성을 위해 직접 확인할 내용"을 펼쳐 직접 확인해 주세요.',
  'kasl.editor.manual.altMeaning': '이미지 설명만 읽어도 이미지가 전하는 뜻을 알 수 있는지',
  'kasl.editor.manual.altMeaning.subject': '이미지 설명의 뜻',
  'kasl.editor.manual.altMeaning.why':
    '이미지를 볼 수 없는 사람은 화면 낭독기가 읽어 주는 설명으로 이미지의 내용을 압니다. 설명이 부족하거나 틀리면 이미지에 담긴 정보를 알 수 없습니다.',
  'kasl.editor.manual.altMeaning.how':
    '이미지를 보지 않고 설명만 읽어 봅니다. 이미지를 본 사람과 같은 내용을 알 수 있어야 합니다. "장식용 이미지"를 선택한 이미지에 전하려는 내용이 들어 있지 않은지도 확인합니다.',
  'kasl.editor.manual.altMeaning.fix':
    '본문에서 이미지를 선택하고 Enter를 누르거나 이미지 아래의 "이미지 설명 편집"을 눌러 이미지가 전하는 내용을 입력합니다. 이미지에 글자나 도표가 있으면 "이미지 내용을 글로 입력"에 그 내용도 입력합니다.',
  'kasl.editor.manual.altMeaning.good': '시청 앞 광장에서 시민 30여 명이 나무를 심는 모습',
  'kasl.editor.manual.altMeaning.bad': '행사 사진',
  'kasl.editor.manual.fakeStructure': '굵은 글씨로 흉내 낸 제목이나 "-"로 흉내 낸 목록이 없는지',
  'kasl.editor.manual.fakeStructure.subject': '제목과 목록의 모양',
  'kasl.editor.manual.fakeStructure.why':
    '화면 낭독기 사용자는 제목만 모아 듣고 필요한 부분으로 바로 이동합니다. 굵게만 표시한 글은 화면 낭독기가 제목으로 알려 주지 않아, 원하는 부분을 찾으려면 처음부터 모두 들어야 합니다. "-"로 시작하는 줄도 목록인지, 항목이 몇 개인지 알려 주지 않습니다.',
  'kasl.editor.manual.fakeStructure.how':
    '제목처럼 보이는 줄에 커서를 두고 도구 모음 "{format}"의 "문단 모양"을 확인합니다. "본문"으로 표시되면 모양만 흉내 낸 제목입니다. 줄 앞에 "-"를 직접 입력한 목록이 있는지도 확인합니다.',
  'kasl.editor.manual.fakeStructure.fix':
    '제목은 도구 모음 "{format}"의 "문단 모양"에서 대제목, 중제목, 소제목 중 하나로 지정합니다. 목록은 직접 입력한 "-"를 삭제하고 같은 "{format}"의 "글머리 기호"나 "번호 매기기"를 누릅니다.',
  'kasl.editor.manual.fakeStructure.good': '"신청 방법"을 "문단 모양"에서 대제목으로 지정',
  'kasl.editor.manual.fakeStructure.bad': '"신청 방법"을 본문으로 두고 굵게만 표시',
  'kasl.editor.manual.sensory': '"오른쪽 표", "빨간 글씨"처럼 모양이나 위치로만 가리키지 않는지',
  'kasl.editor.manual.sensory.subject': '모양이나 위치로 가리키는 말',
  'kasl.editor.manual.sensory.why':
    '화면을 볼 수 없는 사람은 모양과 위치를 알 수 없고, 색을 구분하기 어려운 사람은 "빨간 글씨"가 어느 글씨인지 알 수 없습니다. 휴대전화처럼 좁은 화면에서는 내용의 위치가 달라지기도 합니다.',
  'kasl.editor.manual.sensory.how':
    '본문에서 "오른쪽", "아래", "둥근", "빨간"처럼 위치, 모양, 색을 나타내는 말을 찾습니다. 그 말을 삭제하고 읽어도 무엇을 가리키는지 알 수 있어야 합니다.',
  'kasl.editor.manual.sensory.fix':
    '가리키는 대상의 제목이나 이름을 작성합니다. 이름을 함께 작성하면 위치나 색을 나타내는 말도 사용할 수 있습니다.',
  'kasl.editor.manual.sensory.good': '"2026년 참가비" 표에서 금액을 확인해 주세요.',
  'kasl.editor.manual.sensory.bad': '오른쪽 표에서 금액을 확인해 주세요.',
  'kasl.editor.manual.colorOnly': '색만으로 뜻을 전하지 않는지',
  'kasl.editor.manual.colorOnly.subject': '색으로 전하는 뜻',
  'kasl.editor.manual.colorOnly.why':
    '색을 구분하기 어려운 사람과 흑백으로 인쇄한 글을 읽는 사람은 색의 차이를 알 수 없습니다. 화면 낭독기도 보통 글자 색을 알려 주지 않습니다.',
  'kasl.editor.manual.colorOnly.how':
    '모든 글자가 검은색이라고 생각하고 읽어 봅니다. 마감된 항목이나 꼭 필요한 준비물처럼 색으로 나타낸 뜻을 그대로 알 수 있어야 합니다.',
  'kasl.editor.manual.colorOnly.fix':
    '색으로 나타낸 뜻을 글자나 기호로도 표시합니다. 색은 강조하는 데에만 사용합니다.',
  'kasl.editor.manual.colorOnly.good': '마감된 날짜를 빨간색으로 표시하고 옆에 "마감"이라고 표시함',
  'kasl.editor.manual.colorOnly.bad': '마감된 날짜를 빨간색으로만 표시',
  'kasl.editor.manual.textImage': '글자를 이미지로 추가하지 않았는지',
  'kasl.editor.manual.textImage.subject': '글자가 들어 있는 이미지',
  'kasl.editor.manual.textImage.why':
    '이미지 속 글자는 확대하면 흐려지고, 시력이 낮은 사람이 글자의 모양이나 색을 읽기 편하게 변경할 수도 없습니다. 화면 낭독기는 이미지 속 글자를 읽지 못합니다.',
  'kasl.editor.manual.textImage.how':
    '본문에 안내문, 표, 포스터를 이미지로 추가한 곳이 있는지 확인합니다. 로고나 상표에 들어 있는 글자는 이미지로 추가해도 됩니다.',
  'kasl.editor.manual.textImage.fix':
    '이미지 속 글은 본문에 글로 작성하고, 표는 도구 모음 "{insert}"의 "표 추가"로 만듭니다. 포스터처럼 이미지도 보여 주어야 하면 같은 내용을 본문에도 작성합니다.',
  'kasl.editor.manual.textImage.good':
    '행사의 일시와 장소를 본문에 글로 작성하고 포스터 이미지를 함께 추가함',
  'kasl.editor.manual.textImage.bad': '행사의 일시와 장소가 적힌 포스터 이미지만 추가함',
  'kasl.editor.manual.descriptive': '제목과 링크 문구가 그것만 읽어도 뜻이 통하는지',
  'kasl.editor.manual.descriptive.subject': '제목과 링크 문구',
  'kasl.editor.manual.descriptive.why':
    '화면 낭독기 사용자는 제목이나 링크만 모아 듣고 이동할 곳을 선택하기도 합니다. "안내"나 "여기"만 들리면 무슨 내용인지, 어디로 이동하는지 알 수 없습니다.',
  'kasl.editor.manual.descriptive.how':
    '제목과 링크 문구만 차례로 읽어 봅니다. 제목만 읽어도 이어지는 내용이 무엇인지, 링크 문구만 읽어도 어디로 이동하는지 알 수 있어야 합니다. 링크는 같은 문장을 읽어 어디로 이동하는지 분명하면 그대로 두어도 됩니다.',
  'kasl.editor.manual.descriptive.fix':
    '제목에는 이어지는 내용을 구체적으로 작성합니다. 링크 문구에는 "여기"나 "자세히" 대신 이동할 곳의 이름이나 하는 일을 작성합니다.',
  'kasl.editor.manual.descriptive.good': '2026년 장학생 모집 공고 보기',
  'kasl.editor.manual.descriptive.bad': '여기, 자세히 보기',
  'kasl.editor.manual.language':
    '외국어 문장에 도구 모음 "{format}"의 {icon}"다른 언어 표시"로 언어를 지정했는지',
  'kasl.editor.manual.language.subject': '외국어 문장의 언어',
  'kasl.editor.manual.language.why':
    '화면 낭독기는 언어 표시에 따라 발음을 선택합니다. 표시가 없으면 외국어 문장을 본문 언어의 발음으로 읽어, 듣는 사람이 알아듣기 어렵습니다.',
  'kasl.editor.manual.language.how':
    '본문과 다른 언어로 작성한 문장이나 문단을 찾습니다. 그 글에 커서를 두고 도구 모음 "{edit}"의 "현재 서식 읽기"를 누르면 표시한 언어를 알 수 있습니다. 사람 이름, 전문 용어, 본문의 언어에서 그대로 사용하는 외래어는 표시하지 않아도 됩니다.',
  'kasl.editor.manual.language.fix':
    '외국어로 작성한 부분을 선택하고 도구 모음 "{format}"의 "다른 언어 표시"에서 그 언어를 선택합니다.',
  'kasl.editor.manual.language.good': '"Welcome to our website."를 선택해 영어로 표시',
  'kasl.editor.manual.language.bad': '"Welcome to our website."를 언어 표시 없이 그대로 둠',
  // (?)로 펼치는 설명의 이름과 관련 기준. 번호와 이름은 KWCAG 원문, WCAG 이름은 KWCAG 부속서 A의 한국어 이름이다
  'kasl.editor.manual.part.criteria': '관련 기준',
  'kasl.editor.manual.part.why': '확인하는 이유',
  'kasl.editor.manual.part.how': '확인하는 방법',
  'kasl.editor.manual.part.fix': '수정하는 방법',
  'kasl.editor.manual.part.good': '좋은 예',
  'kasl.editor.manual.part.bad': '나쁜 예',
  'kasl.editor.manual.criterion.kwcag511':
    '한국형 웹 콘텐츠 접근성 지침(KWCAG) {version}의 5.1.1 적절한 대체 텍스트 제공',
  'kasl.editor.manual.criterion.kwcag533':
    '한국형 웹 콘텐츠 접근성 지침(KWCAG) {version}의 5.3.3 명확한 지시사항 제공',
  'kasl.editor.manual.criterion.kwcag541':
    '한국형 웹 콘텐츠 접근성 지침(KWCAG) {version}의 5.4.1 색에 무관한 콘텐츠 인식',
  'kasl.editor.manual.criterion.kwcag642':
    '한국형 웹 콘텐츠 접근성 지침(KWCAG) {version}의 6.4.2 제목 제공',
  'kasl.editor.manual.criterion.kwcag643':
    '한국형 웹 콘텐츠 접근성 지침(KWCAG) {version}의 6.4.3 적절한 링크 텍스트',
  'kasl.editor.manual.criterion.kwcag711':
    '한국형 웹 콘텐츠 접근성 지침(KWCAG) {version}의 7.1.1 기본 언어 표시',
  'kasl.editor.manual.criterion.wcag131':
    '웹 콘텐츠 접근성 지침(WCAG) {version}의 1.3.1 정보 및 관계',
  'kasl.editor.manual.criterion.wcag145':
    '웹 콘텐츠 접근성 지침(WCAG) {version}의 1.4.5 텍스트 이미지',
  'kasl.editor.manual.criterion.wcag312':
    '웹 콘텐츠 접근성 지침(WCAG) {version}의 3.1.2 특정 부분의 언어',
  // 회원 글쓰기의 웹 접근성 안내: 저장을 막지 않는다. 의무처럼 쓰지 않고 누구에게 필요한 것인지 알린다
  'kasl.editor.advice.level': '안내',
  'kasl.editor.advice.intro':
    '"안내"로 표시된 내용은 수정하지 않아도 저장됩니다. 화면 낭독기로 글을 듣는 사람, 소리를 듣지 못하는 사람, 색을 구분하기 어려운 사람도 이 글을 읽을 수 있게 돕는 내용입니다.',
  'kasl.editor.advice.manual.summary':
    '모든 사람이 읽을 수 있는 글을 위해 직접 확인할 내용 ({count}가지)',
  'kasl.editor.advice.manual.intro':
    '화면 낭독기 사용자 등 모든 사람이 이 글을 읽을 수 있는지 자동 검사로 모두 확인하지는 못합니다. "모든 사람이 읽을 수 있는 글을 위해 직접 확인할 내용"을 펼쳐 확인해 주시면 더 많은 사람이 이 글을 읽을 수 있습니다.',
  'kasl.editor.advice.tableNoTitle':
    '표 제목이 없습니다. 제목이 있으면 화면 낭독기로 글을 듣는 사람이 무엇에 대한 표인지 먼저 알 수 있습니다.',
  'kasl.editor.advice.tableNoHeader':
    '표 "{title}": 제목 셀이 없습니다. 첫 행을 제목 행으로 지정하면 화면 낭독기로 글을 듣는 사람이 각 셀이 무엇인지 알 수 있습니다.',
  'kasl.editor.advice.imageAlt':
    '이미지의 대체 텍스트 "{alt}"만으로는 어떤 이미지인지 알 수 없습니다. 이미지를 볼 수 없는 사람에게는 이 글이 이미지를 대신합니다. 이미지가 전하는 내용을 입력해 주세요.',
  'kasl.editor.advice.colorContrast':
    '글자 색 {color}은 배경과 잘 구분되지 않아(대비 {ratio}:1, 기준 {need}:1) 시력이 낮은 사람이 읽기 어렵습니다. 저장하면 기본 글자 색으로 변경됩니다.',
  'kasl.editor.advice.video.title':
    '동영상({title}): 제목이 없습니다. 제목이 있으면 화면 낭독기를 사용하는 사람이 재생하기 전에 어떤 동영상인지 알 수 있습니다.',
  'kasl.editor.advice.video.sound':
    '동영상({title}): 소리를 선택하지 않았습니다. 선택하면 소리를 듣지 못하는 사람에게 필요한 자막이나 대본을 안내해 드립니다.',
  'kasl.editor.advice.video.captions':
    '동영상({title}): 말소리가 있는데 자막이 있다고 표시하지 않았습니다. 자막이 있으면 소리를 듣지 못하는 사람도 내용을 알 수 있습니다.',
  'kasl.editor.advice.video.description':
    '동영상({title}): 화면 해설을 선택하지 않았습니다. 화면 해설은 화면을 보지 못하는 사람에게 화면에만 표시되는 내용을 말로 알려 주는 것입니다.',
  'kasl.editor.advice.video.describedSame':
    '동영상({title}): 화면 해설판이 본 동영상과 같습니다. 화면을 보지 못하는 사람이 같은 동영상을 다시 열게 됩니다. 해설이 소리에 들어 있으면 "해설이 소리에 들어 있음"을 선택해 주세요.',
  'kasl.editor.advice.video.describedCaptions':
    '동영상({title}): 화면 해설판에 자막이 있다고 표시하지 않았습니다. 자막이 있으면 소리를 듣지 못하는 사람도 해설판을 볼 수 있습니다.',
  'kasl.editor.advice.video.transcript':
    '동영상({title}): 대본이 없습니다. 대본이 있으면 소리를 듣지 못하거나 화면을 보지 못하는 사람도 동영상의 내용을 글로 알 수 있습니다.',
  'kasl.editor.lint.headingSkipped':
    '제목 단계를 건너뛰었습니다: {previous} 다음에 {heading} ("{text}")',
  'kasl.editor.lint.headingSkippedFirst':
    '첫 제목이 {heading}입니다. 본문의 제목은 대제목부터 시작합니다 ("{text}")',
  'kasl.editor.lint.headingEmpty': '빈 {heading}이 있습니다.',
  'kasl.editor.lint.tableNoTitle': '표 제목이 없습니다.',
  'kasl.editor.lint.tableSameSummary': '표 "{title}": 제목과 요약이 같습니다.',
  'kasl.editor.lint.tableNoHeader':
    '표 "{title}": 제목 셀이 없습니다. 첫 행을 제목 행으로 지정해 주세요.',
  'kasl.editor.lint.tableTooLarge':
    '표 "{title}": 표가 너무 큽니다. 표 하나는 {rows}행, {columns}열, 셀 {cells}개까지입니다. 표를 나눠 주세요.',
  'kasl.editor.lint.image': '이미지: {reason}',
  'kasl.editor.lint.imageRequested':
    '설명 요청된 이미지가 있습니다. 저장은 되지만 설명이 채워질 때까지 공개할 수 없습니다.',
  'kasl.editor.lint.imageAltRedundant':
    '이미지 "{alt}": 화면 낭독기가 이미 \'이미지\'라고 읽으므로 되풀이됩니다. 사진이라는 사실이 내용이면 그대로 두어도 됩니다.',
  'kasl.editor.lint.missingImage':
    '붙여 넣지 못한 이미지 자리가 남아 있습니다. 이미지를 업로드해 교체하거나 삭제해 주세요.',
  'kasl.editor.lint.video.title':
    '동영상({title}): 제목이 없습니다. [해당 위치로 이동]을 눌러 제목을 입력해 주세요.',
  'kasl.editor.lint.video.titleTooLong': '동영상({title}): 제목은 200자까지 입력할 수 있습니다.',
  'kasl.editor.lint.video.sound':
    '동영상({title}): 소리를 선택하지 않았습니다. [해당 위치로 이동]을 눌러 말소리, 음악·효과음, 소리 없음 중 하나를 선택해 주세요.',
  'kasl.editor.lint.video.captions':
    '동영상({title}): 말소리가 있는데 자막을 확인하지 않았습니다. 자막을 확인해 체크해 주세요.',
  'kasl.editor.lint.video.description':
    '동영상({title}): 화면 해설을 선택하지 않았습니다. [해당 위치로 이동]을 눌러 화면 해설 항목 중 하나를 선택해 주세요.',
  'kasl.editor.lint.video.describedVersion':
    '동영상({title}): 화면 해설판의 주소가 없거나 알아볼 수 없습니다.',
  'kasl.editor.lint.video.describedSame':
    '동영상({title}): 화면 해설판이 본 동영상과 같습니다. 해설이 소리에 들어 있으면 "해설이 소리에 들어 있음"을 선택해 주세요.',
  'kasl.editor.lint.video.describedCaptions':
    '동영상({title}): 화면 해설판의 자막을 확인하지 않았습니다.',
  'kasl.editor.lint.video.transcript':
    '동영상({title}): 대본이 없습니다. 말소리가 없거나 한 사람만 말하는 동영상은 대본을 입력해 주세요.',
  'kasl.editor.lint.cellBlock':
    '표의 셀 안에는 {kind}을(를) 추가할 수 없습니다. 표 밖으로 이동하거나 삭제해 주세요.',
  'kasl.editor.lint.cellBlock.heading': '제목',
  'kasl.editor.lint.cellBlock.blockquote': '인용',
  'kasl.editor.lint.cellBlock.rule': '구분선',
  'kasl.editor.lint.cellBlock.video': '동영상',
  'kasl.editor.lint.cellBlock.table': '표',
  'kasl.editor.lint.nestedTable':
    '표의 셀 안에 표가 있습니다. 표 안에는 표를 추가할 수 없습니다. 안쪽 표를 표 밖으로 이동해 주세요.',
  'kasl.editor.lint.linkInvalid':
    '링크 "{text}"의 주소를 사용할 수 없습니다. 공백 없이 https://, http://, mailto:, tel: 또는 /로 시작하는 주소로 수정해 주세요.',
  'kasl.editor.cell.fixed': '표의 셀 안에는 문단, 목록, 이미지만 추가할 수 있습니다. {changes}',
  'kasl.editor.cell.fixed.heading': '제목은 문단으로 변경했습니다.',
  'kasl.editor.cell.fixed.blockquote': '인용은 풀어서 추가했습니다.',
  'kasl.editor.cell.fixed.rule': '구분선은 제거했습니다.',
  'kasl.editor.cell.fixed.video': '동영상은 표 뒤로 이동했습니다.',
  'kasl.editor.cell.fixed.table': '안쪽 표는 문단으로 풀었습니다.',
  'kasl.editor.lint.linkVague':
    '링크 문구 "{text}"만으로는 어디로 가는지 알 수 없습니다. 화면 낭독기 사용자는 링크만 모아 듣기도 합니다. "자세히" 대신 무엇을 하는 링크인지 작성해 주세요. 예: 2026년 장학생 모집 공고 보기. 같은 문장만 읽어도 어디로 가는지 분명하면 그대로 두어도 됩니다.',
  'kasl.editor.lint.linkUrlText':
    '링크 문구가 주소 "{text}"뿐입니다. 어디로 가는 링크인지 알 수 있는 문구로 입력해 주세요.',
  'kasl.editor.lint.colorContrast':
    '글자 색 {color}의 대비가 {ratio}:1로 기준 {need}:1에 못 미칩니다.',
  'kasl.editor.lint.fillIn': '채우지 않은 곳이 남아 있습니다: {text}',

  // 작성할 자리
  'kasl.editor.fillIn.remaining': '[작성 필요] {count}곳 남음',
  'kasl.editor.fillIn.next': '다음 자리로',
  'kasl.editor.fillIn.none': '남은 "[작성 필요]"가 없습니다.',
  'kasl.editor.fillIn.moved': '{count}곳 가운데 {index}번째를 선택했습니다: {text}',

  // 구조 단위 이동과 찾기 (ATAG A.3.4.1·A.3.5.1)
  'kasl.editor.group.move': '이동',
  'kasl.editor.tool.moveTarget': '이동 대상',
  'kasl.editor.tool.moveTarget.help':
    '이전·다음 버튼과 Alt+PageUp·Alt+PageDown으로 이동할 대상(제목, 표, 이미지, 검사 문제)을 선택합니다. Alt+Shift+PageDown·Alt+Shift+PageUp으로도 변경합니다. 목록은 Enter, Space, Alt+아래 화살표로 엽니다.',
  'kasl.editor.move.kind.heading': '제목',
  'kasl.editor.move.kind.table': '표',
  'kasl.editor.move.kind.image': '이미지',
  'kasl.editor.move.kind.issue': '검사 문제',
  'kasl.editor.tool.movePrev': '이전 {kind}(으)로',
  'kasl.editor.tool.moveNext': '다음 {kind}(으)로',
  'kasl.editor.tool.find': '본문에서 찾기',
  'kasl.editor.move.target':
    '이동 대상: {kind}. Alt+PageDown은 다음 {kind}, Alt+PageUp은 이전 {kind}(으)로 이동합니다.',
  'kasl.editor.move.named': '{kind}: {name}(으)로 이동했습니다.',
  'kasl.editor.move.described': '{kind}(으)로 이동했습니다. {description}',
  'kasl.editor.move.issue': '검사 문제로 이동했습니다. {issues}',
  'kasl.editor.move.issueItem': '{level}: {message}',
  'kasl.editor.move.emptyHeading': '{kind}: 글이 없는 제목으로 이동했습니다.',
  'kasl.editor.move.noneNext': '다음 {kind}이(가) 없습니다.',
  'kasl.editor.move.nonePrev': '이전 {kind}이(가) 없습니다.',
  'kasl.editor.move.noneAtAll': '본문에 {kind}이(가) 없습니다.',
  'kasl.editor.find.label': '본문에서 찾기',
  'kasl.editor.find.input': '찾을 글',
  'kasl.editor.find.help':
    'Enter: 다음, Shift+Enter: 이전, Esc: 닫고 찾은 자리에서 이어서 작성. 이미지 설명·이미지 내용 글, 표 제목·요약, 동영상 제목·대본도 찾습니다.',
  'kasl.editor.find.prev': '이전',
  'kasl.editor.find.prevNamed': '이전 찾은 곳',
  'kasl.editor.find.next': '다음',
  'kasl.editor.find.nextNamed': '다음 찾은 곳',
  'kasl.editor.find.close': '닫기',
  'kasl.editor.find.closeNamed': '본문에서 찾기 닫기',
  'kasl.editor.find.empty': '찾을 글을 입력해 주세요.',
  'kasl.editor.find.none': '찾은 곳이 없습니다.',
  'kasl.editor.find.count': '찾은 곳 {count}개',
  'kasl.editor.find.position': '{index}/{count}',
  'kasl.editor.find.status': '{position}, {where}',
  'kasl.editor.find.at': '{position}. {where}: {text}',
  'kasl.editor.find.wrappedNext': '끝까지 찾아 처음부터 다시 찾았습니다.',
  'kasl.editor.find.wrappedPrev': '처음까지 찾아 끝에서부터 다시 찾았습니다.',
  'kasl.editor.find.in.text': '본문에서 찾음',
  'kasl.editor.find.in.imageAlt': '이미지 설명에서 찾음',
  'kasl.editor.find.in.imageLong': '이미지 내용 글에서 찾음',
  'kasl.editor.find.in.missingAlt': '붙여 넣지 못한 이미지의 원래 설명에서 찾음',
  'kasl.editor.find.in.tableTitle': '표 제목에서 찾음',
  'kasl.editor.find.in.tableSummary': '표 요약에서 찾음',
  'kasl.editor.find.in.videoTitle': '동영상 제목에서 찾음',
  'kasl.editor.find.in.videoTranscript': '동영상 대본에서 찾음',

  // 단축키 도움말
  'kasl.editor.help.title': '편집기 단축키',
  'kasl.editor.help.description':
    'Mac에서는 Ctrl 대신 Command, Alt 대신 Option을 사용합니다. PageUp·PageDown이 없는 키보드는 Fn+↑·Fn+↓입니다. 모든 기능은 도구 모음에도 있습니다.',
  'kasl.editor.help.keyColumn': '키',
  'kasl.editor.help.actionColumn': '동작',
  'kasl.editor.help.toolbar':
    '도구 모음으로 이동. 도구 모음에서는 상하좌우 화살표로 이동하고, 선택 상자의 목록은 Enter, Space, Alt+아래 화살표로 열며, Esc로 본문에 돌아옵니다.',
  'kasl.editor.help.escape': '누른 뒤 Tab 또는 Shift+Tab을 누르면 편집 영역 밖으로 나갑니다.',
  'kasl.editor.help.readFormat':
    '현재 서식 읽기: 문단 종류, 굵게·기울임, 글자 색, 언어, 링크, 표 안의 위치',
  'kasl.editor.help.help': '이 도움말 열기',
  'kasl.editor.help.bold': '굵게',
  'kasl.editor.help.italic': '기울임',
  'kasl.editor.help.paragraph': '본문으로 변경',
  'kasl.editor.help.heading2': '대제목(글 제목 바로 아래 단계)으로 변경. 다시 누르면 본문',
  'kasl.editor.help.heading3': '중제목(대제목 아래 단계)으로 변경. 다시 누르면 본문',
  'kasl.editor.help.heading4': '소제목(중제목 아래 단계)으로 변경. 다시 누르면 본문',
  'kasl.editor.help.undo': '실행 취소',
  'kasl.editor.help.redo': '다시 실행',
  'kasl.editor.help.tab': '표: 다음 셀(마지막 셀에서는 새 행). 목록: 한 단계 들여쓰기',
  'kasl.editor.help.shiftTab': '표: 이전 셀. 목록: 한 단계 내어쓰기',
  'kasl.editor.help.tableTitle': '표 안에서: 표 제목·요약 편집',
  'kasl.editor.help.selectCells': '표 안에서: 셀 여러 개 선택',
  'kasl.editor.help.movePrevNext':
    '이전·다음 제목, 표, 이미지, 검사 문제로 이동(도구 모음 "이동 대상"에서 선택한 것. 처음에는 제목)',
  'kasl.editor.help.moveTarget': '이동 대상 변경(제목 → 표 → 이미지 → 검사 문제)',
  'kasl.editor.help.find':
    '본문에서 찾기(이미지 설명, 표 제목·요약, 동영상 대본까지). Ctrl+F는 브라우저의 찾기입니다',
  'kasl.editor.help.enterOnNode':
    '이미지·동영상을 화살표로 선택한 뒤: 설명(정보) 편집. 이미지가 있던 자리에서는 이미지 업로드',
});
