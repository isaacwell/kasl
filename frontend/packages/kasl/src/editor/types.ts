/*
 * 본문 에디터가 바깥과 주고받는 값의 타입. 에디터 구현(Tiptap)을 가져오지 않는다.
 * 관리자 화면과 회원 화면의 첫 묶음이 이 파일만 읽고, 구현은 나중에 불러온다.
 */
import type { Ref } from 'react';
import type { AltState } from './upload/alt.ts';
import type { ImageSlotInfo, UploadImage } from './upload/types.ts';
import type { ImageLimits } from './upload/image-file.ts';
import type { ContentBackground } from './contrast.ts';

/** 글과 파일의 연결에 두는 이미지 설명 (`file_link`). 저장본 HTML과 따로 주고받는다 */
export interface EditorImageDescription {
  fileId: string;
  altState: AltState;
  /** 대체 텍스트. `DESCRIBED`일 때만 값이 있다 */
  alt: string;
  /** 이미지 내용을 옮긴 글. 없으면 빈 글 */
  longDescription: string;
}

/** 에디터에 넣고 꺼내는 본문: 저장본 HTML과 이미지별 설명 목록 */
export interface EditorDocument {
  /** 허용 목록 HTML. `style`·`id`·`class`가 없다 */
  html: string;
  /** 본문에 든 이미지의 설명. 같은 파일을 두 번 넣어도 항목은 하나다 */
  images: readonly EditorImageDescription[];
}

export type EditorIssueCode =
  | 'headingSkipped'
  | 'headingEmpty'
  | 'tableNoTitle'
  | 'tableSameSummary'
  | 'tableNoHeader'
  | 'tableTooLarge'
  | 'imageNoDescription'
  | 'imageRequested'
  | 'imageAltRedundant'
  | 'missingImage'
  | 'videoNoTitle'
  | 'videoTitleTooLong'
  | 'videoNoSound'
  | 'videoNoCaptions'
  | 'videoNoDescription'
  | 'videoDescribedInvalid'
  | 'videoDescribedSame'
  | 'videoDescribedNoCaptions'
  | 'videoNoTranscript'
  | 'cellBlock'
  | 'nestedTable'
  | 'linkInvalid'
  | 'linkVague'
  | 'linkUrlText'
  | 'colorContrast'
  /** 처리방침 초안의 작성할 자리(`[작성 필요: …]`). `highlightFillIns`를 켠 편집기에서만 낸다 */
  | 'fillIn';

/** 저장 전 검사의 항목 하나 */
export interface EditorIssue {
  /** `error`가 하나라도 있으면 저장할 수 없다. `warning`은 저장은 된다 */
  level: 'error' | 'warning';
  code: EditorIssueCode;
  /** 사용자에게 보일 글 */
  message: string;
  /** 본문 안의 자리. `goToIssue`가 쓴다 */
  pos: number;
}

/** 지금 본문의 저장본과 검사 결과 */
export interface EditorSnapshot extends EditorDocument {
  issues: readonly EditorIssue[];
  /** 오류(`error`)가 없어 저장할 수 있는지 */
  canSave: boolean;
  /** 설명 요청 이미지가 있어 공개할 수 없는지 */
  hasRequestedImages: boolean;
}

/** 이미지를 편집 화면에 보일 주소. 비공개 파일은 서명된 임시 주소다 */
export interface EditorImageSource {
  url: string;
  /** 주소가 만료되는 시각(epoch ms). 에디터가 그 전에 다시 받는다. 만료가 없으면 생략 */
  expiresAt?: number;
  /** 원래 파일 이름. 대체 텍스트에 파일 이름을 쓰지 못하게 하는 데 쓴다 */
  name?: string;
  width?: number;
  height?: number;
  /** 보관본의 크기(바이트) */
  sizeBytes?: number;
}

/** 본문에 넣을 수 있는 동영상 출처 (서버 설정의 목록, CSP의 `frame-src`와 같은 목록) */
export interface EditorVideoProvider {
  /** 저장본의 `data-kasl-video` 값 (예: `youtube`) */
  id: string;
  /** 화면에 보일 이름 (예: "YouTube") */
  label: string;
  /** 동영상 주소에서 id를 뽑는 정규식(문자열). 첫 번째 묶음이 id다. 없으면 id만 입력받는다 */
  urlPatterns?: readonly string[];
}

/** 한 번의 붙여넣기에서 사본을 만들 수 있는 이미지 수(서버의 `ImageCopies.MAX_PER_REQUEST`) */
export const MAX_IMAGE_COPIES = 20;

/** 다른 글에서 복사한 이미지 하나의 사본 요청 */
export interface EditorImageCopyRequest {
  /** 원본 파일 id(media 주소나 `data-kasl-file`에서 읽은 힌트. 서버가 판단한다) */
  fileId: string;
  /** 복사해 온 내용에 있던 대체 텍스트 */
  alt?: string;
}

/** 사본 요청 하나의 결과. 복사할 수 없으면 `copy`가 null이다(사유는 알 수 없다) */
export interface EditorImageCopyResult {
  sourceFileId: string;
  copy: {
    /** 새 파일 id. 이 값만 본문에 넣는다 */
    fileId: string;
    name: string;
    /** 미리 채울 설명 상태. 정하지 못했으면 null(작성자가 고른다) */
    altState: AltState | null;
    alt: string;
    longDescription: string;
  } | null;
}

/** 에디터가 서버와 주고받는 것. 화면(글 편집 폼)이 API를 연결해 넘긴다 */
export interface EditorServices {
  /** 파일 id로 이미지를 보일 주소를 받는다. 만료 전에 에디터가 다시 부른다 */
  getImageSource: (fileId: string, signal: AbortSignal) => Promise<EditorImageSource>;
  /** 이미지 파일을 올린다. 거부 사유는 `UploadError`로 던진다 */
  uploadImage: UploadImage;
  /**
   * 다른 글에서 복사한 이미지로 이 글에 쓸 사본을 만든다(한 번에 {@link MAX_IMAGE_COPIES}개까지).
   * 없으면 그런 이미지는 붙여 넣지 못한 이미지 자리로 남는다
   */
  copyImages?: (items: readonly EditorImageCopyRequest[]) => Promise<EditorImageCopyResult[]>;
  /** 허용된 동영상 출처 목록 */
  listVideoProviders: () => Promise<readonly EditorVideoProvider[]>;
}

export interface EditorLanguage {
  /** BCP 47 코드 (예: `en`) */
  code: string;
  /** 화면에 보일 이름 */
  label: string;
}

/** 바깥(글 편집 폼)이 에디터를 부르는 창구 */
export interface RichTextEditorHandle {
  /** 지금 본문의 저장본, 이미지 설명 목록, 검사 결과 */
  getSnapshot: () => EditorSnapshot;
  /** 편집 영역으로 초점을 옮긴다 */
  focus: () => void;
  /** 검사 항목이 가리키는 본문의 자리로 간다 */
  goToIssue: (issue: EditorIssue) => void;
  /** 본문에서 `index`번째(0부터) 작성할 자리를 고르고 편집 영역으로 초점을 옮긴다. 그런 자리가 없으면 초점만 옮긴다 */
  goToFillIn: (index: number) => void;
}

export interface RichTextEditorProps {
  /** 편집 영역의 이름 (예: "본문") */
  label: string;
  /** 처음 채울 본문. 바뀌어도 다시 읽지 않는다(글을 바꾸려면 `key`를 바꿔 새로 만든다) */
  initialValue?: EditorDocument;
  services: EditorServices;
  /** 본문이 바뀔 때. 저장본은 `handle.getSnapshot()`으로 필요할 때 꺼낸다 */
  onChange?: (handle: RichTextEditorHandle) => void;
  /** 에디터가 준비되면 창구를 넘긴다 */
  handleRef?: Ref<RichTextEditorHandle>;
  /** 대비를 비교할 본문 배경. 기본은 흰색과 관리자 화면의 어두운 바탕 */
  contentBackground?: ContentBackground;
  /** "다른 언어 표시"에서 고를 언어. 기본은 영어·일본어·중국어 등 */
  languages?: readonly EditorLanguage[];
  /**
   * 에디터 아래의 구역("저장 전 검사", "마지막 붙여넣기 결과") 제목의 단계. 기본 2.
   * 화면의 제목 구조에서 에디터가 놓인 자리에 맞춘다(페이지 제목 바로 아래면 2).
   */
  sectionHeadingLevel?: 2 | 3 | 4;
  /**
   * 본문에 이미지를 넣을 수 있는지. 기본 true. 서버가 이미지를 받지 않는 글자 문서는 false로 둔다: 도구 모음에 이미지 버튼이 없고,
   * 붙여넣거나 끌어 놓은 내용에서 이미지를 빼고 글자와 표만 넣은 뒤 뺀 수를 알린다
   */
  images?: boolean;
  /** 본문에 동영상을 넣을 수 있는지. 기본 true. 글과 표만 쓰는 문서는 false로 둔다: 도구 모음에 동영상 버튼이 없다 */
  videos?: boolean;
  /** 본문 이미지 슬롯의 안내 값. 기본은 코어의 `content` 슬롯(표시 760, 보관 1520, 세로 4096) */
  imageSlot?: ImageSlotInfo;
  /** 이미지 파일의 한도(크기, 화소). 넘으면 올리기 전에 이유와 [줄여서 업로드]를 보인다. 기본은 관리자 올리기의 한도 */
  imageLimits?: ImageLimits;
  /**
   * 본문 이미지에 저장할 수 있는 설명 상태. 기본은 셋 모두다. 저장하면 바로 공개되는 종류(단일 페이지형)는 서버가 설명을 요청해 둔
   * 이미지를 받지 않으므로 `['DESCRIBED', 'DECORATIVE']`를 줘 "설명 요청"을 고르지 못하게 한다
   */
  imageDescriptionStates?: readonly AltState[];
  /**
   * 작성할 자리(`[작성 필요: …]`)를 칠하고, 편집기 위에 남은 수와 [다음 자리로]를, 저장 전 검사에 경고를 둔다.
   * 처리방침 편집기만 켠다. 강조는 편집 화면의 꾸밈이라 저장본에 남지 않는다
   */
  highlightFillIns?: boolean;
}
