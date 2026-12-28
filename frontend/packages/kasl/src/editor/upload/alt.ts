/** 이미지 설명 상태. 글과 파일의 연결마다 하나다 */
export type AltState = 'DESCRIBED' | 'DECORATIVE' | 'REQUESTED';

/** 이미지 하나의 설명. 저장하려면 `altState`가 셋 중 하나여야 한다 */
export interface ImageDescription {
  /** 아직 고르지 않았으면 null */
  altState: AltState | null;
  /** 대체 텍스트. `DESCRIBED`일 때만 뜻이 있다 */
  alt: string;
  /** 이미지 내용을 옮긴 글: 포스터의 글자, 도표의 내용. 없으면 빈 글 */
  longDescription: string;
  /**
   * "이미지에 글자나 도표가 있음"을 체크했는지. 화면에서만 쓰고 저장하지 않는다. 없으면 저장된 글(`longDescription`)이 있는지로 정한다:
   * 글이 있는 이미지는 체크된 채로 열린다
   */
  hasText?: boolean;
}

/** 서버가 받는 이미지 설명의 길이(`ImageDescriptionRequest`의 `MAX_ALT`·`MAX_LONG_DESCRIPTION`) */
export const IMAGE_TEXT_MAX = { alt: 500, longDescription: 5000 } as const;

export const EMPTY_DESCRIPTION: ImageDescription = { altState: null, alt: '', longDescription: '' };

/**
 * 이미지 내용을 글로 받는 상태인지("이미지에 글자나 도표가 있음"). 장식용은 내용이 없는 이미지라 받지 않는다.
 */
export function imageHasText(description: ImageDescription): boolean {
  if (description.altState === 'DECORATIVE') return false;
  return description.hasText ?? description.longDescription.trim() !== '';
}

/**
 * 화면의 값을 저장할 값으로 바꾼다. 쓰지 않는 칸의 글(체크를 푼 이미지 내용, "대체 텍스트 입력"이 아닐 때의 대체 텍스트)은
 * 화면에만 남아 있고 저장하지 않는다.
 */
export function savedDescription(description: ImageDescription): ImageDescription {
  return {
    altState: description.altState,
    alt: description.altState === 'DESCRIBED' ? description.alt.trim() : '',
    longDescription: imageHasText(description) ? description.longDescription.trim() : '',
  };
}

/** 설명을 저장할 수 없는 이유 */
export type AltProblem = 'missingState' | 'empty' | 'generic' | 'fileName' | 'textMissing';

/** 웹 접근성 문제를 안내만 하는 화면(회원 글)에서도 꼭 있어야 하는 것: 대체 텍스트를 입력하거나 장식용을 고른다 */
export const ALT_ALWAYS_REQUIRED: ReadonlySet<AltProblem> = new Set(['missingState', 'empty']);

/** 설명이 아닌 값: 이미지라는 사실만 말한다 */
const GENERIC_ALT = /^(이미지|사진|그림|image|img|photo|picture|pic)$/i;
/** 이미지 파일 이름처럼 끝나는 값 */
const FILE_NAME_ALT = /\.(png|jpe?g|gif|webp|svg|bmp|heic|heif|avif|tiff?)$/i;

/**
 * 설명이 저장할 수 있는 상태인지 본다. 문제없으면 null.
 * 서버도 같은 규칙으로 다시 확인한다. 화면은 미리 알려 줄 뿐이다.
 *
 * @param fileName 올린 파일의 이름. 대체 텍스트가 이것과 같으면 거부한다
 */
export function altProblem(description: ImageDescription, fileName?: string): AltProblem | null {
  if (description.altState === null) return 'missingState';
  if (description.altState === 'DESCRIBED') {
    const problem = altTextProblem(description, fileName);
    if (problem !== null) return problem;
  }
  return imageHasText(description) && description.longDescription.trim() === ''
    ? 'textMissing'
    : null;
}

function altTextProblem(description: ImageDescription, fileName?: string): AltProblem | null {
  const alt = description.alt.trim();
  if (alt === '') return 'empty';
  if (GENERIC_ALT.test(alt)) return 'generic';
  if (FILE_NAME_ALT.test(alt)) return 'fileName';
  if (fileName !== undefined && fileName !== '') {
    const name = fileName.trim().toLowerCase();
    const stem = name.replace(/\.[^.]+$/, '');
    const value = alt.toLowerCase();
    if (value === name || value === stem) return 'fileName';
  }
  return null;
}

/**
 * 대체 텍스트가 "이미지"라는 사실을 되풀이하는지 (KWCAG 5.1.1). 화면 낭독기가 이미 "이미지"·"그래픽"이라고 읽으므로
 * "행사장 사진", "사진: 행사장", "행사장 사진입니다"는 같은 말을 두 번 듣게 된다. **막지 않고 경고만 한다**: "MRI 이미지", "가족 그림"처럼
 * 이미지의 종류가 곧 내용인 경우가 있어 사람이 판단한다.
 */
export function altRedundant(alt: string): boolean {
  const value = alt
    .trim()
    .replace(/[.。!?]+$/u, '')
    .trim();
  if (value === '' || GENERIC_ALT.test(value)) return false;
  return (
    /(이미지|사진|그림|image|photo|picture)$/iu.test(value) ||
    /^(이미지|사진|그림|image|photo|picture)\s*:/iu.test(value) ||
    /(이미지|사진|그림)\s*입니다$/u.test(value)
  );
}

/** 문제별 오류 문구의 키. `t(ALT_PROBLEM_MESSAGE[problem])`으로 읽는다 */
export const ALT_PROBLEM_MESSAGE = {
  missingState: 'kasl.altFields.error.missingState',
  empty: 'kasl.altFields.error.empty',
  generic: 'kasl.altFields.error.generic',
  fileName: 'kasl.altFields.error.fileName',
  textMissing: 'kasl.altFields.error.textMissing',
} as const satisfies Record<AltProblem, KaslEditorMessageKey>;
import { type KaslEditorMessageKey } from '../messages/index.ts';
