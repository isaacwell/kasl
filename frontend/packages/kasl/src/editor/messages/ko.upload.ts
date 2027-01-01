import { defineMessages } from '../../i18n/dictionary.ts';

/** 업로드 부품(이미지 업로드, 문서 첨부) 문구(한국어). `ko.ts`가 합친다. */
export const koEditorUpload = defineMessages({
  // 이미지 설명 (대체 텍스트 / 장식용 / 설명 요청)
  'kasl.altFields.state': '이미지 설명',
  'kasl.altFields.stateHelp': '하나를 선택해야 저장할 수 있습니다.',
  'kasl.altFields.described': '대체 텍스트 입력',
  'kasl.altFields.describedHelp': '이미지가 전하는 내용을 글로 입력합니다.',
  'kasl.altFields.decorative': '장식용 이미지',
  'kasl.altFields.decorativeHelp':
    '내용을 전달하지 않는 장식용 이미지입니다. 화면 낭독기가 읽지 않고 건너뜁니다.',
  'kasl.altFields.requested': '설명 요청',
  'kasl.altFields.requestedHelp': '다른 관리자가 입력합니다. 그때까지 이 글은 공개할 수 없습니다.',
  'kasl.altFields.alt': '대체 텍스트',
  'kasl.altFields.altHelp':
    '이미지를 볼 수 없는 사람에게 읽어 줄 글입니다. 파일 이름이나 "사진" 같은 말은 사용할 수 없습니다. 끝에 "~이미지"·"~사진"을 붙이거나 주변 글과 같은 말을 되풀이하지 않습니다. 예: 시청 앞 광장에서 시민 30여 명이 나무를 심는 모습',
  'kasl.altFields.altHelp.advice':
    '이미지를 볼 수 없는 사람에게 읽어 줄 글입니다. 이미지가 전하는 내용을 입력합니다. 예: 시청 앞 광장에서 시민 30여 명이 나무를 심는 모습',
  'kasl.altFields.altHelp.withText':
    '무엇을 담은 이미지인지만 짧게 입력합니다. 이미지 속 글자와 도표의 내용은 "이미지 내용을 글로 입력"에 입력하므로 여기에 다시 입력하지 않습니다. 예: 겨울 음악회 안내 포스터',
  'kasl.altFields.altDisabledHelp': '"대체 텍스트 입력"을 선택했을 때만 입력합니다.',
  'kasl.altFields.hasText': '이미지에 글자나 도표가 있음',
  'kasl.altFields.hasTextHelp':
    '포스터·안내문·조직도·그래프이면 체크합니다. 이미지 속 글자는 확대하면 흐려지고 화면 낭독기가 읽지 못하므로, 방문자에게 표시할 글을 함께 입력합니다. 사진이면 체크하지 않습니다.',
  'kasl.altFields.hasTextDisabledHelp':
    '장식용 이미지에는 체크할 수 없습니다. 글자나 도표가 있으면 "이미지 설명"에서 "대체 텍스트 입력"을 선택합니다.',
  'kasl.altFields.text': '이미지 내용을 글로 입력',
  'kasl.altFields.textHelp':
    '이미지 속 글자를 모두 옮겨 적고, 도표는 내용을 풀어서 입력합니다. 글은 되도록 이미지 대신 본문 글로 작성합니다. 예: 조직도라면 "대표 아래 사무국이 있고, 사무국 아래 총무팀·사업팀·홍보팀이 있습니다."',
  'kasl.altFields.textHelp.more':
    '방문자가 이미지에 있는 "글로 보기" 버튼을 누르면 이 글이 표시됩니다.',
  'kasl.altFields.text.unsaved':
    '입력한 이미지 내용은 저장되지 않습니다. "이미지에 글자나 도표가 있음"을 다시 체크하면 입력한 글이 그대로 나타납니다.',
  'kasl.altFields.error.missingState':
    '이미지 설명을 선택하지 않았습니다. "이미지 설명"에서 하나를 선택해 주세요.',
  'kasl.altFields.error.empty':
    '대체 텍스트가 비어 있습니다. 이미지가 전하는 내용을 입력해 주세요.',
  'kasl.altFields.error.generic':
    '"이미지", "사진" 같은 말은 설명이 아닙니다. 이미지가 전하는 내용을 입력해 주세요.',
  'kasl.altFields.error.fileName':
    '파일 이름은 대체 텍스트로 사용할 수 없습니다. 이미지가 전하는 내용을 입력해 주세요.',
  'kasl.altFields.error.textMissing':
    '이미지 내용을 글로 입력해 주세요. 이미지에 글자나 도표가 없으면 "이미지에 글자나 도표가 있음"의 체크를 해제해 주세요.',

  // 업로드 공통
  'kasl.upload.dropHint': '파일을 여기에 끌어 놓아도 됩니다.',
  'kasl.upload.error.blocked': '보안 검사에서 차단된 파일입니다. 업로드하지 않았습니다.',
  'kasl.upload.error.scanUnavailable':
    '지금은 보안 검사를 할 수 없어 업로드하지 못했습니다. 잠시 후 다시 시도해 주세요.',
  'kasl.upload.error.unscannable':
    '암호가 걸렸거나 너무 복잡해 검사할 수 없는 파일입니다. 암호를 해제해 다시 업로드해 주세요.',
  'kasl.upload.error.tooTall': '세로가 너무 깁니다. 세로 {height}px 이하로 나눠서 업로드해 주세요.',
  'kasl.upload.error.tooTallGeneric': '세로가 너무 깁니다. 나눠서 업로드해 주세요.',
  'kasl.upload.error.overLimit':
    '원본이 너무 큽니다(용량 또는 픽셀 수). 줄여서 다시 업로드해 주세요.',
  'kasl.upload.error.interlaced':
    '인터레이스 방식의 PNG는 받지 않습니다. 인터레이스 없이 다시 저장해 업로드해 주세요.',
  'kasl.upload.error.unsupported': '받지 않는 형식의 파일입니다.',
  'kasl.upload.error.tooLarge': '파일이 너무 큽니다. {limit} 이하의 파일만 업로드할 수 있습니다.',
  'kasl.upload.error.quotaExceeded':
    '회원 한 사람이 업로드할 수 있는 이미지의 총 용량을 넘었습니다. 더 작은 이미지를 업로드하거나, 전에 등록한 글에서 필요 없는 이미지를 삭제한 뒤 다시 업로드해 주세요.',
  'kasl.upload.error.failed':
    '업로드하지 못했습니다. 연결을 확인하고 파일을 다시 선택해 주세요. 계속되면 운영 담당자에게 알려 주세요.',

  // 이미지 업로드
  'kasl.imageField.pick': '이미지 파일 선택',
  'kasl.imageField.descriptionLater':
    '이미지를 업로드하면 그 이미지의 설명(대체 텍스트)을 입력합니다.',
  'kasl.imageField.replace': '다른 이미지로 교체',
  'kasl.imageField.remove': '이미지 제거',
  'kasl.imageField.removed': '{name}을(를) 제거했습니다.',
  'kasl.imageField.help.width': '권장 크기: 가로 {width}px 이상.',
  'kasl.imageField.help.aspect':
    '권장 비율 {aspect}. 비율이 달라도 업로드할 수 있고, 기준점을 중심으로 잘라 표시합니다.',
  'kasl.imageField.help.maxHeight': '세로는 {height}px까지입니다.',
  'kasl.imageField.help.formats':
    'JPEG, PNG, WebP, GIF 파일을 업로드할 수 있습니다. WebP와 GIF는 업로드할 때 JPEG나 PNG로 변환되고, 움직이는 GIF는 첫 장면만 남습니다.',
  'kasl.imageField.info': '{name}, 가로 {width}px, 세로 {height}px, {size}',
  'kasl.imageField.statusLabel': '상태',
  'kasl.imageField.stage.checking': '{name}: 파일을 확인하는 중입니다.',
  'kasl.imageField.stage.converting': '{name}: 업로드할 수 있는 형식으로 변환하는 중입니다.',
  'kasl.imageField.stage.shrinking': '{name}: 이미지를 줄이는 중입니다.',
  'kasl.imageField.stage.uploading': '{name}: 업로드하는 중입니다.',
  'kasl.imageField.progress': '{percent}% 업로드했습니다.',
  'kasl.imageField.progressLabel': '업로드 진행',
  'kasl.imageField.done': '{name}을(를) 업로드했습니다. 가로 {width}px, 세로 {height}px.',
  'kasl.imageField.cancel': '업로드 취소',
  'kasl.imageField.canceled': '업로드를 취소했습니다.',
  'kasl.imageField.note.converted':
    '업로드할 수 있는 형식(JPEG 또는 PNG)으로 변환해 업로드했습니다.',
  'kasl.imageField.note.firstFrameOnly': '움직이는 이미지라 첫 장면만 남았습니다.',
  'kasl.imageField.note.small': '가로가 권장 크기({width}px)보다 작아 흐리게 표시될 수 있습니다.',
  'kasl.imageField.note.shrunk': '브라우저에서 줄여서 업로드했습니다.',
  'kasl.imageField.shrink': '줄여서 업로드',
  'kasl.imageField.reject.title': '{name}: 업로드하지 않았습니다',
  'kasl.imageField.reject.bytes':
    '원본 용량이 {limit}를 넘습니다. [줄여서 업로드]를 누르면 이 브라우저가 이미지를 줄여서 업로드합니다.',
  'kasl.imageField.reject.pixels':
    '원본의 픽셀 수가 한도({limit} 픽셀)를 넘습니다. [줄여서 업로드]를 누르면 이 브라우저가 이미지를 줄여서 업로드합니다.',
  'kasl.imageField.reject.progressivePixels':
    '점진적(progressive) 방식의 JPEG는 {limit} 픽셀까지만 받습니다. [줄여서 업로드]를 누르면 이 브라우저가 이미지를 줄여서 업로드합니다.',
  'kasl.imageField.reject.interlaced':
    '인터레이스 방식의 PNG는 받지 않습니다. 인터레이스 없이 다시 저장해 업로드해 주세요.',
  'kasl.imageField.reject.heic':
    'HEIC 형식은 받지 않습니다. JPEG로 변환해 업로드해 주세요. 아이폰에서는 사진을 선택할 때 자동으로 JPEG로 변환됩니다.',
  'kasl.imageField.reject.unsupported':
    '이미지 파일이 아니거나 받지 않는 형식입니다. JPEG, PNG, WebP, GIF 파일을 업로드해 주세요.',
  'kasl.imageField.reject.tooTall':
    '세로가 너무 깁니다(저장하면 {height}px). 세로 {limit}px 이하로 나눠서 업로드해 주세요.',
  'kasl.imageField.reject.convertFailed':
    '이 브라우저에서 형식을 변환하지 못했습니다. JPEG나 PNG로 변환해 업로드해 주세요.',
  'kasl.imageField.reject.shrinkFailed':
    '이 기기에서는 이미지를 줄이지 못했습니다. 아이폰에서는 큰 이미지를 처리하지 못할 수 있습니다. 다른 프로그램으로 줄여서 업로드해 주세요.',
  'kasl.imageField.focal': '기준점',
  'kasl.imageField.focalHelp':
    '화면 비율에 맞춰 잘라 표시할 때 남길 곳입니다. 파일은 잘리지 않습니다.',
  'kasl.imageField.focal.center': '가운데',
  'kasl.imageField.focal.top': '위',
  'kasl.imageField.focal.bottom': '아래',
  'kasl.imageField.focal.left': '왼쪽',
  'kasl.imageField.focal.right': '오른쪽',
  'kasl.imageField.onlyOne': '이미지는 한 번에 하나만 업로드합니다. 첫 번째 파일만 받았습니다.',
});
