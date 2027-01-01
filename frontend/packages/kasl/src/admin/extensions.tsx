import type { ActionStatusControl } from './ActionStatus.tsx';
import {
  type ComponentType,
  type ReactNode,
  type RefObject,
  createContext,
  useContext,
} from 'react';
import type { LocalizedText } from '../i18n/dictionary.ts';
import type { AdminNavEntry } from './AdminLayout.tsx';
import type { BodyFieldHandle } from './content/BodyField.tsx';
import type { ImageDescriptionView } from './content/types.ts';

/*
 * 선택 모듈이 코어의 관리자 화면에 끼우는 자리.
 *
 * 코어의 화면(본문 칸, 이미지 설명 칸, 번역 만들기, 상단 막대)은 자리만 두고, 모듈이 그 자리에 놓을 부품을
 * `createAdminApp({ extensions })`로 넘긴다. 지금 이 자리를 쓰는 모듈은 AI(`@isaacwell/kasl/ai/admin`)뿐이다.
 * 모듈을 넣지 않은 사이트는 아무것도 넘기지 않으므로 자리가 비고, 그 모듈의 코드와 API 호출이 관리자 번들에 없다.
 */

/**
 * 편집 화면이 다루는 글. 만들기 화면이면 `id`가 없다. AI 작성 보조와 대체 텍스트 제안은 그 글을 편집할 권한(만들기면 그 메뉴의
 * CREATE, 고치기면 UPDATE)이 있는 사람만 부를 수 있고, 서버가 이 값으로 확인한다
 */
export interface EditTarget {
  /** 그 글을 다루는 관리자 메뉴의 키(저장할 때 쓰는 권한의 메뉴). 예: 게시판 글은 `board` */
  menu: string;
  /** 고치는 글의 id. 만들기 화면이면 null */
  id: number | null;
}

/** 글 편집 화면의 작성 보조 자리가 받는 것 */
export interface WritingAssistProps {
  /** 이 화면이 다루는 글 */
  target: EditTarget;
  /** 본문 칸의 창구. 지금 본문을 읽고(`snapshot`), 사람이 [적용]하면 본문을 바꾼다(`replace`) */
  body: RefObject<BodyFieldHandle | null>;
  /** 제목 칸. 주면 제목 제안을 [제목에 적용]할 수 있다 */
  title?: { value: string; apply: (value: string) => void };
  /**
   * 제안을 글에 적용했을 때. 편집 화면은 이때부터 저장 요청에 `aiAssist: "WRITING"`을 싣는다.
   * 제안을 보기만 하고 적용하지 않았으면 불리지 않는다.
   */
  onApplied: () => void;
}

/** 이미지 설명 칸의 대체 텍스트 제안 자리가 받는 것 */
export interface AltTextSuggestProps {
  fileId: string;
  /**
   * 이미지가 쓰일 글의 정보(제목 등). 편집 화면이 `ImageContext`로 알린 값이다. 빈 글자면 보내지 않는다.
   * 사람이 쓴 글이라 서버가 개인정보를 검사한다(전화번호·이메일은 확인 뒤 전송).
   */
  context: string;
  /** 이미지를 쓰는 편집 화면의 글(`ImageContext`의 `target`). 없으면 제안 버튼을 그리지 않는다 */
  target: EditTarget | null;
  /** 사람이 제안을 설명 칸에 넣기로 했을 때. 칸에 들어간 값은 사람이 고쳐서 저장한다 */
  onUse: (suggestion: { alt: string; longDescription: string }) => void;
  /** 제안을 쓰지 않고 "설명 요청"으로 두기로 했을 때. "설명 요청"으로 저장할 수 없는 자리면 없다 */
  onRequest: (() => void) | undefined;
}

/** "번역 만들기"에 넣을 번역 초안 */
export interface TranslationSuggestion {
  title: string;
  html: string;
  images: ImageDescriptionView[];
}

/** "번역 만들기"의 AI 번역 초안 자리가 받는 것 */
export interface TranslationDraftProps {
  type: string;
  id: number;
  /** 번역할 언어 */
  locale: string;
  /** 사람이 초안을 폼에 넣기로 했을 때. 넣은 뒤 고쳐서 저장한다 */
  onUse: (suggestion: TranslationSuggestion) => void;
}

/** 게시판 편집 화면의 "이 게시판의 댓글" 자리에 넘기는 값 */
export interface BoardCommentSummaryProps {
  /** 편집 중인 게시판 */
  boardId: number;
}

/**
 * 글 편집 화면의 게시 설정 단에 놓는 "댓글" 자리에 넘기는 값. 댓글 모듈이 그 글의 댓글 상태(쓸 수 있음·닫힘)와
 * [댓글 닫기]·[댓글 다시 열기]를 그린다. 그 종류가 댓글 대상이 아니거나 볼 권한이 없으면 아무것도 그리지 않는다
 */
export interface PostCommentStatusProps {
  /** 댓글 대상 종류(서버 `CommentTarget`의 콘텐츠 종류 이름). 예: 게시판 글은 `board-post` */
  type: string;
  /** 글의 id */
  id: number;
  /** 구역 제목의 단계. 기본 3(게시 설정 단 안) */
  headingLevel?: 2 | 3;
}

/**
 * 사이트 설정 화면의 한 탭 맨 위에 모듈이 놓는 전용 구역. 구역이 다루는 키는 일반 설정 카드에서 빠진다.
 * 구역은 스스로 권한을 확인하고 쓸 수 없으면 아무것도 그리지 않는다
 */
export interface SettingsSection {
  /** 구역을 놓을 탭(설정 묶음 id) */
  group: string;
  /** 구역이 다루는 설정 키. 이 키들은 탭의 일반 카드로 그리지 않는다 */
  keys: readonly string[];
  component: ComponentType;
  /** 최고관리자에게만 보이는 구역이면 true */
  superAdminOnly?: boolean;
}

/** 관리자 회원 상세에 더한 구역의 부품이 받는 것 */
export interface MemberDetailSectionProps {
  /** 보고 있는 회원의 번호 */
  memberId: number;
  /**
   * 구역의 끝에 있는 상태 줄. 저장을 시작하면 `start()`, 끝나면 `succeed()`나 `finish(문구)`, 실패하면 `fail(오류)`을 부른다. 줄은
   * 화면이 그리고 화면 낭독기로 읽힌다: 부품에서 `<ActionStatus>`를 또 그리지 않는다
   */
  status: ActionStatusControl;
}

/** 사이트의 기능이 관리자 회원 상세(`/members/:id`)의 "회원 정보" 탭에 더하는 구역 (`defineFeatureAdmin({ memberDetailSections })`) */
export interface MemberDetailSection {
  /** 구역의 이름. 소문자·숫자·붙임표이고 사이트에서 겹치지 않는다 */
  id: string;
  /** 구역의 제목. 화면이 `<h2>`로 그린다 */
  title: LocalizedText;
  /**
   * 구역의 API가 쓰는 메뉴 키(`@RequiresPermission(menu = …)`와 같은 글자). 이 메뉴의 조회 권한이 없는 관리자에게는 그리지 않는다.
   * 서버에 개인정보를 다루는 메뉴(`AdminMenu.withPersonalData()`)로 등록해야 한다: 그래야 누가 누구의 정보를 열람했는지 감사 로그에
   * 남는다. 등록하지 않았으면 내용 대신 안내를 보인다
   */
  menu: string;
  component: ComponentType<MemberDetailSectionProps>;
}

export interface AdminExtensions {
  writingAssist?: ComponentType<WritingAssistProps>;
  /** 사이트 설정 화면의 전용 구역. 여러 모듈의 것을 이어 붙인다 */
  settingsSections?: readonly SettingsSection[];
  /** 관리자 회원 상세의 사이트 구역. 기능의 선언(`defineFeatureAdmin`)에서 모은다 */
  memberDetailSections?: readonly MemberDetailSection[];
  /** 게시판 편집 화면의 "이 게시판의 댓글" 줄(댓글 모듈). 쓸 수 없으면 아무것도 그리지 않는다 */
  boardCommentSummary?: ComponentType<BoardCommentSummaryProps>;
  /** 글 편집 화면의 게시 설정 단에 놓는 글 단위 댓글 상태와 [댓글 닫기](댓글 모듈). 쓸 수 없으면 아무것도 그리지 않는다 */
  postCommentStatus?: ComponentType<PostCommentStatusProps>;
  altTextSuggest?: ComponentType<AltTextSuggestProps>;
  translationDraft?: ComponentType<TranslationDraftProps>;
  /** 상단 막대(표시 이름 앞)에 놓을 것. 스스로 쓸 수 있는지 확인하고 아니면 아무것도 그리지 않는다 */
  headerActions?: ComponentType;
  /**
   * 본문 오른쪽의 곁 패널. 쓸 수 있을 때 `SidePanel`을 그리고, 열기 버튼은 `headerActions`에 `SidePanelToggle`로 둔다.
   * 쓸 수 없으면 아무것도 그리지 않는다(그러면 열기 버튼도 그려지지 않는다)
   */
  sidePanel?: ComponentType;
  /**
   * 메뉴 항목을 더 거르는 훅. 모듈이 넘긴 메뉴 항목 가운데 지금 쓸 수 없는 것(꺼진 기능)을 감춘다.
   * 서버의 메뉴·권한으로 거른 뒤에 부른다. 훅이므로 화면마다 한 번, 늘 같은 순서로 불린다.
   * 거를 조건을 아직 모르면(서버에 묻는 중) `pending`을 참으로 돌려준다(`NavFilter`).
   */
  useNavFilter?: () => NavFilter;
}

/**
 * 모듈이 메뉴 항목을 거르는 조건과, 그 조건이 확정되었는지.
 *
 * `pending`이 참인 동안 관리자 배치는 메뉴의 묶음 목록을 그리지 않고 기다린다. 메뉴를 먼저 그린 뒤에 항목이 끼어들면
 * 그 아래 링크가 한 줄씩 밀려, 누르던 링크가 포인터 밑에서 빠지고 누른 것이 엉뚱한 곳에 닿는다.
 * 그래서 "아직 모름"을 반드시 밝히게 하고, 확정된 뒤에 한 번만 그린다. 묻는 쪽은 기한을 두어 `pending`이 끝없이 이어지지 않게 한다.
 * `pending`인 동안의 `filter`는 아직 모르는 항목을 감춘 조건이다(메뉴 밖에서 보이는 메뉴 목록 `useAdminNav`가 이것으로 거른다).
 */
export interface NavFilter {
  /** 거를 조건을 아직 모르는지 */
  pending: boolean;
  /** 남길 항목이면 참 */
  filter: (item: AdminNavEntry) => boolean;
}

/**
 * "번역 만들기"를 지원하는 콘텐츠 종류 하나 (백엔드 `ContentType.withTranslation`을 붙인 콘텐츠 종류의 이름).
 * 번역 현황의 링크와, 번역 글을 만든 뒤 옮겨 갈 편집 화면의 주소를 여기서 안다.
 */
export interface TranslationType {
  /** 서버의 종류 이름. 예: `board-post` */
  type: string;
  /** 화면에 보일 종류 이름. 예: "게시글" */
  label: LocalizedText;
  /** 그 글의 편집 화면 주소(관리자 주소 아래) */
  editPath: (id: number) => string;
}

interface ExtensionContextValue {
  extensions: AdminExtensions;
  translationTypes: readonly TranslationType[];
}

const EMPTY: ExtensionContextValue = { extensions: {}, translationTypes: [] };
const ExtensionContext = createContext<ExtensionContextValue>(EMPTY);

export interface AdminExtensionsProviderProps {
  extensions?: AdminExtensions | undefined;
  translationTypes?: readonly TranslationType[] | undefined;
  children: ReactNode;
}

/** 관리자 앱이 감싼다(`createAdminApp`). 부품을 따로 테스트할 때는 직접 감싼다 */
export function AdminExtensionsProvider({
  extensions,
  translationTypes,
  children,
}: AdminExtensionsProviderProps) {
  return (
    <ExtensionContext.Provider
      value={{ extensions: extensions ?? {}, translationTypes: translationTypes ?? [] }}
    >
      {children}
    </ExtensionContext.Provider>
  );
}

const NO_SECTIONS: readonly SettingsSection[] = [];

/** 모듈이 사이트 설정 화면에 놓는 전용 구역 */
export function useSettingsSections(): readonly SettingsSection[] {
  return useContext(ExtensionContext).extensions.settingsSections ?? NO_SECTIONS;
}

const NO_MEMBER_SECTIONS: readonly MemberDetailSection[] = [];

/** 사이트의 기능이 회원 상세에 더한 구역 */
export function useMemberDetailSections(): readonly MemberDetailSection[] {
  return useContext(ExtensionContext).extensions.memberDetailSections ?? NO_MEMBER_SECTIONS;
}

/** 등록된 번역 종류 모두. 종류 키로 편집 화면을 찾는 화면(개인정보 노출 점검)이 쓴다 */
export function useTranslationTypes(): readonly TranslationType[] {
  return useContext(ExtensionContext).translationTypes;
}

/** 등록된 번역 종류. 없는 종류면 undefined */
export function useTranslationType(type: string): TranslationType | undefined {
  return useContext(ExtensionContext).translationTypes.find((candidate) => candidate.type === type);
}

/**
 * 글 편집 화면의 작성 보조 자리. 본문 칸 뒤에 둔다. 모듈이 없으면 아무것도 그리지 않는다.
 *
 * ```tsx
 * <BodyField handleRef={body} … />
 * <WritingAssistSlot target={{ menu: 'notice', id }} body={body} title={{ value: title.value, apply: title.onChange }} onApplied={markAiUsed} />
 * ```
 */
export function WritingAssistSlot(props: WritingAssistProps) {
  const Part = useContext(ExtensionContext).extensions.writingAssist;
  return Part === undefined ? null : <Part {...props} />;
}

/**
 * 게시판 편집 화면의 "이 게시판의 댓글" 자리. 댓글 모듈이 없으면 아무것도 그리지 않는다.
 * 게시판 모듈은 댓글 모듈을 모르므로 댓글 모듈이 이 자리에 요약과 댓글 설정으로 가는 링크를 놓는다.
 */
export function BoardCommentSummarySlot(props: BoardCommentSummaryProps) {
  const Part = useContext(ExtensionContext).extensions.boardCommentSummary;
  return Part === undefined ? null : <Part {...props} />;
}

/**
 * 글 편집 화면의 "댓글" 자리. 게시 설정 단(`EditLayout`의 `aside`)에 둔다. 댓글 모듈이 없으면 아무것도 그리지 않는다.
 * 새 글(아직 id가 없는 글)에는 두지 않는다.
 */
export function PostCommentStatusSlot(props: PostCommentStatusProps) {
  const Part = useContext(ExtensionContext).extensions.postCommentStatus;
  return Part === undefined ? null : <Part {...props} />;
}

const ImageContextValue = createContext<{ value: string; target: EditTarget | null }>({
  value: '',
  target: null,
});

export interface ImageContextProps {
  /** 이 화면의 이미지가 쓰일 글의 정보. 보통 글의 제목이다 */
  value: string;
  /** 이 화면이 다루는 글. 대체 텍스트 제안은 이 글을 편집할 권한이 있어야 부를 수 있다 */
  target?: EditTarget | null | undefined;
  children: ReactNode;
}

/**
 * 편집 화면이 "이 화면의 이미지는 이런 글에 쓰인다"를 알리는 자리. 이미지 설명 칸의 대체 텍스트 제안이
 * 이 값을 요청의 `context`로 함께 보낸다(같은 사진도 글에 따라 설명이 달라진다).
 * 감싸지 않은 화면에서는 이미지 파일만 보낸다. AI 모듈이 없는 사이트에서는 아무 일도 하지 않는다.
 *
 * ```tsx
 * <ImageContext value={title.value} target={{ menu: 'notice', id }}>
 *   <AdminForm …>…</AdminForm>
 * </ImageContext>
 * ```
 */
export function ImageContext({ value, target = null, children }: ImageContextProps) {
  return (
    <ImageContextValue.Provider value={{ value, target }}>{children}</ImageContextValue.Provider>
  );
}

/** 이미지 설명 칸의 대체 텍스트 제안 자리. 편집 화면이 알린 글의 정보와 글(`ImageContext`)을 함께 넘긴다 */
export function AltTextSuggestSlot(props: Omit<AltTextSuggestProps, 'context' | 'target'>) {
  const Part = useContext(ExtensionContext).extensions.altTextSuggest;
  const { value, target } = useContext(ImageContextValue);
  return Part === undefined ? null : <Part {...props} context={value} target={target} />;
}

/** "번역 만들기"의 AI 번역 초안 자리 */
export function TranslationDraftSlot(props: TranslationDraftProps) {
  const Part = useContext(ExtensionContext).extensions.translationDraft;
  return Part === undefined ? null : <Part {...props} />;
}

/** 곁 패널의 모듈 자리 */
export function SidePanelSlot() {
  const Part = useContext(ExtensionContext).extensions.sidePanel;
  return Part === undefined ? null : <Part />;
}

const KEEP_ALL: NavFilter = { pending: false, filter: () => true };
const useKeepAll = () => KEEP_ALL;

/** 모듈이 메뉴 항목을 더 거르는 조건과 그 조건이 확정되었는지. 모듈이 주지 않았으면 바로 확정이고 모두 남긴다 */
export function useNavFilterSlot(): NavFilter {
  const useFilter = useContext(ExtensionContext).extensions.useNavFilter ?? useKeepAll;
  return useFilter();
}

/** 상단 막대의 모듈 자리 */
export function HeaderActionsSlot() {
  const Part = useContext(ExtensionContext).extensions.headerActions;
  return Part === undefined ? null : <Part />;
}
