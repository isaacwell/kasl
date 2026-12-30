import {
  type FormHTMLAttributes,
  type InputHTMLAttributes,
  type ReactNode,
  type Ref,
  type RefCallback,
  type TextareaHTMLAttributes,
  useId,
  useMemo,
  useState,
} from 'react';
import { SelectCombobox } from '../headless/SelectCombobox.tsx';
import {
  type CharacterCount,
  groupedErrorProps,
  useCharacterCount,
  useField,
} from '../headless/form.ts';
import { useKaslT } from '../i18n/react.tsx';
import { IconButton, TextLink } from './Button.tsx';
import { CheckIcon, ChevronDownIcon, ErrorIcon, QuestionIcon } from './icons.tsx';
import {
  LISTBOX_INDICATOR_CLASS,
  LISTBOX_OPTION_CLASS,
  POPUP_LISTBOX_CLASS,
  SELECT_CHEVRON_CLASS,
} from './options.ts';

/**
 * 한 줄 입력·여러 줄 입력·선택 칸의 모양. 기본 요소를 감싸는 부품(검색 칸, 콤보 상자 등)이 함께 쓴다.
 * 채움 + 아래 선 2px(line-strong), 위 모서리만 둥글다. 초점이면 채움은 그대로이고 네 변 2px 초점 색, 오류는 위험 색 바탕에
 * 아래 선 2px 위험 색(초점이면 네 변 2px 위험 색)이다. 채움은 놓인 판(흰 판, 회색 상자)에 따라 바뀐다.
 * 선명하게·Windows 대비 테마의 모양도 `kasl-control`(`controls.css`)이 맡는다.
 * 칸 안의 흐린 안내 글(placeholder)은 쓰지 않으므로 그 색을 정하지 않는다: 예시는 도움말(`help`)에 쓴다
 * (`accessibility-design-rules.md` 21, ESLint `kasl/no-placeholder`).
 */
export const controlClass = 'kasl-control min-h-10 w-full px-3 py-1.5 text-base';
/** 칸의 레이블: 굵기 600으로 칸 사이에서 눈에 먼저 띄게 한다 */
export const labelClass = 'text-text font-semibold';
/** 도움말·글자 수: 보조 글자 색, 글자 크기 토큰 `help`(관리자 15px) */
export const helpClass = 'text-text-muted text-help';
/** 필수 표시 "(필수)"의 글자: 레이블과 같은 줄, 보통 굵기, 위험 색. 뜻은 글자가 전하고 색은 보조다 (KWCAG 5.4.1) */
export const requiredClass = 'text-danger font-normal';
/** 선택 표시(" (선택)"): 보조 글자색, 보통 굵기 */
export const optionalClass = 'text-text-muted font-normal';
/** 레이블과 (?) 버튼을 한 줄에 놓는 줄. 공개 화면 모듈의 칸도 같은 것을 쓴다 */
export const labelRowClass = 'flex min-h-6 flex-wrap items-center gap-x-1';
/**
 * 칸 아래 한 줄: 도움말(왼쪽)과 글자 수(오른쪽). 좁으면 줄을 바꿔 글자 수가 도움말 아래 오른쪽으로 간다.
 * 공개 화면 모듈의 칸도 같은 것을 쓴다
 */
export const helpRowClass = 'flex flex-wrap items-start justify-between gap-x-4 gap-y-1';
/** 도움말 줄 오른쪽의 글자 수. 도움말 없이 혼자 있어도 오른쪽에 붙는다 */
export const countClass = 'text-text-muted text-help ms-auto tabular-nums';
/** 오류 문구: 색만이 아니라 ⊗ 아이콘(`ErrorIcon`)과 글로 알린다. 아이콘은 문구 앞에 둔다 (KWCAG 5.4.1) */
export const errorClass = 'text-danger flex items-start gap-1 font-medium';

/** 오류 문구 앞의 ⊗ 아이콘(장식). `errorClass`를 준 요소의 첫 자식으로 둔다. 공개 화면 모듈의 칸 오류도 같은 것을 쓴다 */
export function FieldErrorIcon() {
  return <ErrorIcon className="mt-0.5 size-5 shrink-0" />;
}

/**
 * 선택 칸(고르기만 하는 콤보 상자)의 칸 모양: 입력란(`controlClass`)에 꺾쇠 자리와 고르지 않았을 때의 옅은 안내 글.
 * 관리자 `SelectField`와 공개 화면 모듈의 선택 칸(`site-ui`의 `selectClassNames`)이 함께 쓴다.
 */
export const selectControlClass = `${controlClass} group relative flex cursor-pointer items-center pe-10 text-start data-empty:text-text-muted aria-disabled:cursor-not-allowed`;
/**
 * 체크박스·라디오는 24×24px (KWCAG 6.1.3). 직접 그려(`kasl-check`) 초점 선이 모양(둥근 네모, 원)을 따른다.
 * 체크박스 켜짐은 채움 토큰, 라디오의 고름은 대표 색의 테두리와 점이다
 */
export const checkClass = 'kasl-check size-6 shrink-0';

export interface FormProps extends FormHTMLAttributes<HTMLFormElement> {
  children: ReactNode;
  /**
   * 폼 폭을 48rem으로 묶지 않는다. 안에서 폭을 나누는 틀(관리자 글 편집 화면의 두 단 배치 `EditLayout`)이 쓴다.
   * 그 틀은 본문 단의 칸을 다시 48rem까지로 묶는다(`formColumnClass`). 본문 편집기가 있는 한 단 폼에는 주지 않아도 된다:
   * 편집기는 저절로 남은 너비를 모두 쓴다
   */
  wide?: boolean;
}

/**
 * 칸을 세로로 쌓는 단의 폭. 48rem까지이고, 본문 편집기를 놓은 단은 놓인 자리의 너비를 모두 쓰면서 편집기와
 * `width="wide"`인 칸(제목)만 그만큼 넓힌다. 나머지 칸과 글은 48rem 그대로다. 편집기를 넣은 화면마다 폭을 따로 정하지 않게
 * 스타일(`controls.css`의 `kasl-form`)이 편집기가 있는지 보고 정한다. 관리자 폼, 두 단 화면의 본문 단, 공개 폼이 함께 쓴다
 */
export const formColumnClass = 'kasl-form';

/**
 * 글이 읽기 좋은 폭(48rem). 폼의 폭과 도움말 문단(`HelpParagraph`)의 폭이 같아, 구역 제목 아래 설명과 폼 안 묶음 칸의 설명이
 * 같은 너비에서 줄을 바꾼다
 */
const READABLE_WIDTH = 'max-w-3xl';

/**
 * 폼 (관리자·공개 화면 공용. 관리자 화면에서는 `AdminForm`이라는 이름으로도 가져온다).
 * 브라우저의 말풍선 검증을 끄고(`noValidate`) 오류를 칸 옆에 글자로 보인다. 상태는 `useForm`(headless)이 갖는다.
 * 제출 버튼은 입력 칸 뒤에 둔다 (KWCAG 5.3.2).
 * 스크립트가 준비되기 전에 브라우저가 폼을 직접 보내도 입력한 값이 주소에 실리지 않게 `method`의 기본값은 `post`다.
 *
 * 폼 안의 부품이 띄운 대화상자(본문 에디터의 "이미지 추가" 등)는 문서에서는 폼 밖(포털)에 그려지지만, 그 대화상자의 폼이 낸 `submit`은 React 트리를 따라 이 폼까지 올라온다.
 * 그 제출은 이 폼의 것이 아니므로 넘기지 않는다 (넘기면 대화상자의 [넣기]가 글 전체를 저장해 버린다).
 */
export function Form({ className = '', children, onSubmit, wide = false, ...rest }: FormProps) {
  // 칸 사이 28px, 폭은 48rem까지(한 줄이 너무 길어지지 않게. 본문 편집기만 더 넓다). 검색 폼(필터 줄)은 가로로 놓이므로 폭을 묶지 않는다
  const width = rest.role === 'search' ? '' : wide ? 'w-full' : `w-full ${formColumnClass}`;
  return (
    <form
      method="post"
      noValidate
      className={`flex flex-col gap-7 ${width} ${className}`.replaceAll(/\s+/g, ' ').trim()}
      onSubmit={(event) => {
        if (event.target !== event.currentTarget) return;
        onSubmit?.(event);
      }}
      {...rest}
    >
      {children}
    </form>
  );
}

export interface FieldCommon {
  /** 보이는 레이블. 자리 표시 글자(placeholder)로 대신하지 않는다 (KWCAG 7.3.2) */
  label: string;
  /**
   * 칸 아래에 **늘 보이는** 도움말. 칸의 `aria-describedby`가 가리킨다. 예시를 칸 안의 placeholder로 두지 않는다
   * (`accessibility-design-rules.md` 21). 늘 보여야 하는 것만 둔다: 형식 제약(예: "#과 16진수 여섯 자리"), 되돌릴 수 없는 효과,
   * 법적 고지. 그 밖의 풀이는 `moreHelp`(접힘)로 둔다
   */
  help?: ReactNode;
  /** 오류 문구: 원인과 고칠 방법 (7.3.1) */
  error?: string | undefined;
  required?: boolean;
  /**
   * 레이블 끝에 " (선택)"을 붙인다(필수 표시와 같은 자리·같은 띄어쓰기). 모든 선택 칸에 붙이지 않는다: 동의 체크박스(법 제22조의
   * 필수·선택 구분), 방문자·회원이 채우는 폼의 필수가 아닌 칸, 관리자 화면에서 주변이 모두 필수인데 예외로 선택인 칸에만 쓴다.
   * 레이블 문자열에 "(선택)"·"(필수)"를 직접 적지 않는다(검사가 막는다)
   */
  optional?: boolean;
}

/**
 * 칸의 폭. 값의 길이에 맞춰 정해진 다섯 가운데 고른다(임의 px를 쓰지 않는다). 레이블·도움말·오류도 이 폭 안에 놓인다.
 *
 * | 값 | 최대 폭 | 쓰는 곳 |
 * | --- | --- | --- |
 * | `sm` | 12rem | 날짜, 시각, 숫자, 짧은 코드 |
 * | `md` | 20rem | 선택 칸, 이름, 전화번호, 이메일 |
 * | `lg` | 32rem | 주소(URL), 한 줄 설명 |
 * | `full` | 폼 폭(기본, 48rem까지) | 여러 줄 입력, 한 줄 전체를 쓰는 칸 |
 * | `wide` | 본문 편집기와 같은 폭 | 본문 편집기 위의 제목. 편집기가 없는 폼에서는 `full`과 같다 |
 *
 * 좁은 화면에서는 모두 화면 폭까지 줄어든다(최대 폭만 정한다).
 */
export type FieldWidth = 'sm' | 'md' | 'lg' | 'full' | 'wide';

const FIELD_WIDTH_CLASS: Record<FieldWidth, string> = {
  sm: 'w-full max-w-48',
  md: 'w-full max-w-80',
  lg: 'w-full max-w-lg',
  full: '',
  wide: 'w-full max-w-none',
};

/** 칸 폭(`FieldWidth`)의 클래스. 칸 부품이 아닌 것(직접 만든 입력 묶음)을 같은 폭에 맞출 때 쓴다 */
export function fieldWidthClass(width: FieldWidth | undefined): string {
  return FIELD_WIDTH_CLASS[width ?? 'full'];
}

export interface FieldWidthProps {
  /** 칸의 폭. 기본 `full` */
  width?: FieldWidth | undefined;
}

export interface FormSectionProps {
  /** 구역 제목. 폼 안에서 h2(관리자 화면의 본문 제목이 h1)다 */
  title: string;
  /** 제목 아래 한두 줄 설명. 구역의 여러 칸에 함께 걸리는 안내를 여기 둔다 */
  description?: ReactNode;
  /** 제목의 단계. 기본 2 */
  headingLevel?: 2 | 3;
  children: ReactNode;
}

/**
 * 폼의 구역: 제목(h2)과 설명, 그 아래 칸들. 긴 폼을 몇 덩어리로 나눠 어디까지 왔는지 보이고,
 * 화면 낭독기 사용자는 제목으로 건너뛴다. `<section aria-labelledby>`라 구역 이름이 읽힌다.
 * 구역 안의 칸 사이도 28px이다.
 */
export function FormSection({ title, description, headingLevel = 2, children }: FormSectionProps) {
  const id = useId();
  const Heading = `h${headingLevel}` as const;
  return (
    <section aria-labelledby={id} className="flex flex-col gap-7" data-kasl-form-section="">
      <div className="border-line flex flex-col gap-1 border-b pb-2">
        <Heading id={id} className="text-lg font-bold">
          {title}
        </Heading>
        {description !== undefined && <p className={helpClass}>{description}</p>}
      </div>
      {children}
    </section>
  );
}

export interface FieldRowProps {
  children: ReactNode;
}

/**
 * 짧은 칸 여럿을 한 줄에 놓는다. 자리가 모자라면(좁은 화면, 확대) 다음 줄로 넘어가 세로로 쌓인다(뷰포트가 아니라
 * 놓인 자리의 폭을 따른다). 칸마다 12rem 이상을 차지하고, 폭(`width`)을 준 칸은 그 최대 폭을 넘지 않는다.
 * 같은 줄의 칸은 읽는 순서도 왼쪽에서 오른쪽이다(화면 순서 = 코드 순서).
 */
export function FieldRow({ children }: FieldRowProps) {
  return (
    <div
      className="*:field-row-item flex flex-wrap items-start gap-x-4 gap-y-7"
      data-kasl-field-row=""
    >
      {children}
    </div>
  );
}

/** 법 근거 하나: 법령 이름, 조항, 한두 줄 요약, 국가법령정보센터 원문 주소 */
export interface LegalBasisInfo {
  /** 법령 이름(「」 없이). 예: "디지털포용법 시행령" */
  law: string;
  /** 조항. 원문 그대로(항·호·별표). 예: "제23조 ①, 별표 3 제3호" */
  article: string;
  /** 법의 요구를 한두 줄로 */
  summary: string;
  /** 국가법령정보센터 원문 주소. 예: `https://www.law.go.kr/법령/디지털포용법시행령` */
  href: string;
}

/**
 * 도움말을 늘 보일 것과 접어 둘 것으로 나누는 속성. `FieldShell`을 쓰는 칸과 선택·체크박스·라디오·스위치 칸이 받는다.
 */
export interface FieldHelpProps {
  /**
   * 접어 두는 보조 도움말. 레이블 옆의 (?) 버튼(이름 "〈레이블〉 도움말", `aria-expanded`·`aria-controls`)을 누르면
   * 레이블 줄 바로 아래, 칸 앞에 펼쳐진다. 마우스를 올리면 뜨는 툴팁·팝업은 쓰지 않는다(키보드·터치로 열 수 없고 확대하면 가린다)
   */
  moreHelp?: ReactNode;
  /**
   * 늘 보이는 도움말(`help`)이 법에서 온 요구를 말하면 그 근거. 도움말 문장 끝에 [관련 법령] 버튼을 두고,
   * 누르면 같은 자리 아래에 법령 이름·조항·요약·원문 링크가 펼쳐진다. `help`가 있어야 보인다
   */
  basis?: LegalBasisInfo | undefined;
}

/** 필수 표시. 레이블 끝에 붙인다 */
export function RequiredMark() {
  const t = useKaslT();
  // 필수 표시는 기호(*)나 색이 아니라 글자로 한다
  return <span className={requiredClass}>{` (${t('kasl.a11y.required')})`}</span>;
}

/** 선택 표시. 필수 표시와 같은 자리·같은 띄어쓰기로 레이블 끝에 붙인다 */
export function OptionalMark({ className = optionalClass }: { className?: string }) {
  const t = useKaslT();
  return <span className={className}>{` (${t('kasl.a11y.optional')})`}</span>;
}

/** 레이블 끝의 필수·선택 표시. 둘 다 아니면 아무것도 그리지 않는다 */
export function FieldMark({
  required,
  optional,
}: {
  required?: boolean | undefined;
  optional?: boolean | undefined;
}) {
  if (required === true) return <RequiredMark />;
  if (optional === true) return <OptionalMark />;
  return null;
}

/**
 * 칸 아래의 오류 문구. 칸의 `aria-describedby`가 이 `id`를 가리킨다.
 * 칸에 딸리지 않은 오류(목록 묶음의 오류, 실패 알림)는 `id` 없이 쓰고, 알려야 하면 `role="alert"`을 준다.
 */
export function FieldError({
  id,
  role,
  children,
}: {
  id?: string | undefined;
  role?: 'alert';
  children: ReactNode;
}) {
  return (
    <p id={id} role={role} className={errorClass}>
      <FieldErrorIcon />
      {children}
    </p>
  );
}

/** 펼친 보조 도움말·법 근거의 모양: 왼쪽 굵은 선과 한 단 올린 바탕(같은 자리에 펼친 것임을 보인다) */
const PANEL_CLASS = 'border-line-strong bg-surface-raised flex flex-col gap-1 border-s-4 px-3 py-2';

/**
 * 글줄에 끼워 넣는 버튼의 세로 자리. `middle`은 라틴 소문자의 가운데라 한글 글줄에서는 1px쯤 낮아 그만큼 올린다.
 * (?) 버튼과 [관련 법령] 버튼이 나란히 놓이므로 같은 자리를 쓴다
 */
const IN_TEXT_CLASS = 'relative -top-px align-middle';

/** 접은 도움말 하나의 상태와 연결 id (APG Disclosure) */
function useDisclosure() {
  const [open, setOpen] = useState(false);
  const id = useId();
  return {
    open,
    id,
    buttonProps: {
      'aria-expanded': open,
      'aria-controls': id,
      onClick: () => {
        setOpen((current) => !current);
      },
    },
  };
}

/**
 * 보조 도움말을 여는 (?) 버튼과 펼친 자리. `moreHelp`가 없으면 그리지 않는다.
 * 칸 부품이 아닌 칸(색 칸, 본문 편집기)도 같은 버튼을 쓰도록 내보낸다: `button`은 레이블 옆, `panel`은 버튼이 있는 줄
 * 바로 다음(칸·선택지·늘 보이는 도움말 앞)에 둔다. 고르거나 적기 전에 읽을 글이고, 누른 버튼 곁에 나와야 눌린 것을 안다
 */
export function useMoreHelp(label: string, moreHelp: ReactNode) {
  const t = useKaslT();
  const disclosure = useDisclosure();
  if (moreHelp === undefined || moreHelp === null) return { button: null, panel: null };
  return {
    button: (
      <IconButton
        size="sm"
        label={t('kasl.form.moreHelp', { label })}
        className="self-center"
        data-kasl-more-help=""
        {...disclosure.buttonProps}
      >
        <QuestionIcon />
      </IconButton>
    ),
    panel: (
      <div
        id={disclosure.id}
        hidden={!disclosure.open}
        className={`${PANEL_CLASS} w-full max-w-3xl ${helpClass}`}
      >
        {moreHelp}
      </div>
    ),
  };
}

export interface LegalBasisProps {
  /** 무엇의 근거인지. 버튼의 이름 "〈subject〉의 관련 법령"가 된다(보이는 글 "관련 법령"를 담는다, 2.5.3) */
  subject: string;
  basis: LegalBasisInfo;
}

/**
 * 법 근거 안내. 도움말 문장 끝에 놓는 [관련 법령] 버튼과, 누르면 같은 자리 바로 아래에 펼쳐지는 법령 이름·조항·요약·원문 링크.
 * 각주·팝업·툴팁은 쓰지 않는다. 초점은 버튼에 남고(APG Disclosure) 누를 영역은 24px 이상이다(2.5.8).
 * `{button}`은 문장 끝에, `{panel}`은 그 문단 바로 뒤에 둔다. 칸의 도움말이면 칸의 `basis` 속성이 이것을 그린다.
 */
export function useLegalBasis({ subject, basis }: LegalBasisProps) {
  const t = useKaslT();
  const disclosure = useDisclosure();
  return {
    button: (
      <button
        type="button"
        aria-label={t('kasl.form.basis.of', { subject })}
        data-kasl-legal-basis=""
        className={`${IN_TEXT_CLASS} border-line-button text-text hover:bg-surface-raised rounded-control ms-1 inline-flex min-h-6 cursor-pointer items-center gap-0.5 border px-1.5 text-sm font-semibold`}
        {...disclosure.buttonProps}
      >
        {t('kasl.form.basis')}
        <ChevronDownIcon
          className={`size-4 shrink-0 ${disclosure.open ? 'rotate-180' : ''}`.trim()}
        />
      </button>
    ),
    panel: (
      <div id={disclosure.id} hidden={!disclosure.open} className={`${PANEL_CLASS} text-help`}>
        <p className="font-semibold">
          {t('kasl.form.basis.law', { law: basis.law, article: basis.article })}
        </p>
        <p>{basis.summary}</p>
        <p>
          <TextLink href={basis.href} newWindow>
            {t('kasl.form.basis.source', { law: basis.law })}
          </TextLink>
        </p>
      </div>
    ),
  };
}

export interface HelpParagraphProps {
  children: ReactNode;
  id?: string | undefined;
  className?: string | undefined;
  /** (?) 버튼의 이름 "〈subject〉 도움말"과 관련 법령 버튼의 이름 "〈subject〉의 관련 법령"에 쓸 말. 문단이 딸린 절·상자의 제목 */
  subject: string;
  /** 문단 끝의 [관련 법령] 버튼과 문단 뒤의 펼친 자리. 없으면 문단만 */
  basis?: LegalBasisInfo | undefined;
  /**
   * 접어 두는 보조 설명(배경, 예시, 자세한 이유, 대표 밖의 다른 근거). 문단 끝에 (?) 버튼을 두고 펼친 글은 문단 바로 뒤에 둔다.
   * 칸의 `moreHelp`와 같은 버튼·같은 규칙이다(이름 "〈subject〉 도움말", `aria-expanded`·`aria-controls`, 툴팁·팝업 없음)
   */
  moreHelp?: ReactNode;
  /** 문단 끝, (?)·관련 법령 버튼 앞에 둘 것 */
  after?: ReactNode;
}

/**
 * 칸이 아닌 곳(절·구역 설명, 안내 상자, 대화상자 설명, 묶음 칸의 설명, 볼 수만 있는 설정 등)의 도움말 문단.
 * 늘 보이는 문장(의무·절차·경고·금지) 끝에 (?) 버튼(`moreHelp`)과 [관련 법령] 버튼(`basis`)을 두고, 펼친 자리는 문단 바로 뒤에
 * 그 순서로 둔다(문단 안에 블록을 넣지 않는다). 문단은 `<p>`라 안에 목록을 둘 수 없다: 목록은 문단 앞이나 `moreHelp` 밖에 둔다.
 */
export function HelpParagraph({ basis, ...rest }: HelpParagraphProps) {
  return basis === undefined ? (
    <HelpParagraphText {...rest} legal={null} />
  ) : (
    <HelpParagraphWithBasis {...rest} basis={basis} />
  );
}

function HelpParagraphWithBasis({
  basis,
  ...rest
}: Omit<HelpParagraphProps, 'basis'> & { basis: LegalBasisInfo }) {
  const legal = useLegalBasis({ subject: rest.subject, basis });
  return <HelpParagraphText {...rest} legal={legal} />;
}

function HelpParagraphText({
  children,
  id,
  className,
  subject,
  moreHelp,
  after,
  legal,
}: Omit<HelpParagraphProps, 'basis'> & {
  legal: { button: ReactNode; panel: ReactNode } | null;
}) {
  const more = useMoreHelp(subject, moreHelp);
  return (
    <>
      {/* 구역의 설명이든 폼 안 묶음 칸의 설명이든 같은 폭에서 줄을 바꾼다(폼의 폭과 같다). 폭을 따로 준 문단은 그 폭을 쓴다 */}
      <p
        {...(id === undefined ? {} : { id })}
        className={
          className === undefined
            ? READABLE_WIDTH
            : /(^|\s)max-w-/.test(className)
              ? className
              : `${READABLE_WIDTH} ${className}`
        }
      >
        {children}
        {after !== undefined && after !== null && <> {after}</>}
        {more.button !== null && (
          <>
            {' '}
            {/* 버튼(32px)이 줄(24px)보다 높다: 글줄의 가운데에 맞추고 위아래로 넘치는 만큼 당겨 줄 간격을 벌리지 않는다 */}
            <span className={`${IN_TEXT_CLASS} -my-1 inline-flex`}>{more.button}</span>
          </>
        )}
        {legal?.button}
      </p>
      {more.panel}
      {legal?.panel}
    </>
  );
}

/**
 * 칸 아래 한 줄: 왼쪽에 늘 보이는 도움말(과 관련 법령 버튼), 오른쪽에 글자 수. 둘 다 없으면 그리지 않는다.
 * 좁으면 줄을 바꿔 글자 수가 도움말 아래 오른쪽으로 간다. 도움말 문단에는 관련 법령 버튼의 글이 들어가지 않는다(칸의 설명이 깔끔하다).
 */
function HelpRow({
  label,
  help,
  helpId,
  basis,
  count,
}: {
  label: string;
  help: ReactNode;
  helpId: string;
  basis: LegalBasisInfo | undefined;
  count: CharacterCount | null | undefined;
}) {
  if (help === undefined && (count === null || count === undefined)) return null;
  return (
    <div className={helpRowClass}>
      {help !== undefined && (
        <div className="min-w-0 flex-1 basis-56">
          <p id={helpId} className={`${helpClass} inline`}>
            {help}
          </p>
          {basis !== undefined && <BasisButton subject={label} basis={basis} />}
        </div>
      )}
      {count !== null && count !== undefined && <CharacterCountValue count={count} />}
    </div>
  );
}

/** 도움말 끝의 관련 법령 버튼. 펼친 자리는 도움말 문단 바로 뒤(같은 상자 안)에 둔다 */
function BasisButton({ subject, basis }: LegalBasisProps) {
  const legal = useLegalBasis({ subject, basis });
  return (
    <>
      {legal.button}
      {legal.panel}
    </>
  );
}

export interface FieldShellProps extends FieldCommon, FieldHelpProps, FieldWidthProps {
  field: ReturnType<typeof useField>;
  children: ReactNode;
  /** 글자 수(`useCharacterCount`). 도움말과 같은 줄 오른쪽에 보인다 */
  count?: CharacterCount | null;
}

/**
 * 레이블·도움말·오류를 칸과 연결하는 틀. 기본 요소를 감싼 새 부품(검색 칸, 스핀 버튼 등)도 이것으로 감싼다.
 * 연결 속성(`id`, `aria-describedby`, `aria-invalid`)은 `useField`(headless)가 만든다.
 *
 * 배치: 레이블(굵게, 필수면 "(필수)") [(?)] → 펼친 보조 도움말 → 칸 → 한 줄에 도움말(왼쪽)과 글자 수(오른쪽) → 오류.
 * 보조 도움말(`moreHelp`)은 칸의 설명(`aria-describedby`)에 넣지 않는다: 접어 둔 글까지 칸마다 읽히면 길어진다.
 * 펼친 글은 버튼 바로 다음, 칸 앞에 있어 읽는 순서로 닿는다.
 */
export function FieldShell({
  label,
  help,
  moreHelp,
  basis,
  error,
  required,
  optional,
  field,
  children,
  count,
  width,
}: FieldShellProps) {
  const more = useMoreHelp(label, moreHelp);
  return (
    <div
      className={`flex flex-col gap-1.5 ${fieldWidthClass(width)}`.trim()}
      data-kasl-field=""
      data-kasl-width={width}
    >
      {/* 펼친 글도 레이블 줄 안(제 줄)에 둔다: 필터 줄의 subgrid에서 직계 자식이 늘면 입력칸이 옆 칸과 어긋난다 */}
      <div className={`${labelRowClass} gap-y-1.5`}>
        <label {...field.labelProps} className={labelClass}>
          {label}
          <FieldMark required={required} optional={optional} />
        </label>
        {more.button}
        {more.panel}
      </div>
      {children}
      <HelpRow label={label} help={help} helpId={field.helpProps.id} basis={basis} count={count} />
      {count !== null && count !== undefined && <CharacterCountAlerts count={count} />}
      {error !== undefined && error !== '' && (
        <FieldError id={field.errorProps.id}>{error}</FieldError>
      )}
    </div>
  );
}

interface CharacterCountProps {
  /**
   * `maxLength`를 주면 칸 아래에 글자 수("37/200")를 보이고, 넘친 글을 자르지 않고 오류로 알리며 그 폼의 제출을 막는다
   * (`useCharacterCount`). 형식이 정해진 짧은 값(색 `#rrggbb`, 시각 `09:00` 등)은 `false`로 끄면 글자 수 없이
   * 브라우저 `maxLength`를 그대로 쓴다
   */
  characterCount?: boolean;
}

/** ref 하나에 요소를 넣는다(함수 ref면 부르고, 객체 ref면 `current`에 둔다) */
function assignRef<T>(ref: Ref<T> | undefined, node: T | null): void {
  if (typeof ref === 'function') {
    ref(node);
    return;
  }
  if (ref !== undefined && ref !== null) {
    Object.assign(ref, { current: node });
  }
}

/** 칸의 ref와 글자 수의 ref를 하나로 묶는다 */
export function useMergedRef<T>(
  outer: Ref<T> | undefined,
  inner: RefCallback<T> | undefined,
): Ref<T> {
  return useMemo(() => {
    if (inner === undefined) return outer ?? null;
    return (node: T | null) => {
      inner(node);
      assignRef(outer, node);
    };
  }, [outer, inner]);
}

/** 칸 연결 속성에 글자 수의 설명과 넘침 오류를 더한다 */
function withCount(
  controlProps: ReturnType<typeof useField>['controlProps'],
  count: CharacterCount | null,
) {
  if (count === null) return controlProps;
  const describedBy = [...count.describedBy, controlProps['aria-describedby']]
    .filter((each) => each !== undefined)
    .join(' ');
  return {
    ...controlProps,
    'aria-invalid': count.overBy > 0 ? true : controlProps['aria-invalid'],
    'aria-describedby': describedBy,
  };
}

/**
 * 칸 아래의 글자 수(도움말 줄의 오른쪽). 보이는 "37/200"은 화면 낭독기에 숨긴다(매 글자 읽히지 않게).
 * 넘치면 위험 색에 더해 아래에 글로 된 오류(`CharacterCountAlerts`)가 나온다: 색만으로 넘침을 알리지 않는다 (KWCAG 5.4.1).
 * 강제 색 모드에서도 글자로 남고, 확대하면 줄을 바꾼다
 */
function CharacterCountValue({ count }: { count: CharacterCount }) {
  const t = useKaslT();
  const tooLong = count.overBy > 0;
  return (
    <p
      aria-hidden="true"
      data-kasl-character-count=""
      className={`ms-auto tabular-nums ${tooLong ? 'text-danger text-help font-medium' : helpClass}`}
    >
      {t('kasl.form.count.value', { length: count.length, max: count.max })}
    </p>
  );
}

/** 글자 수의 숨은 한도 안내(칸의 설명)와 넘침 오류 */
function CharacterCountAlerts({ count }: { count: CharacterCount }) {
  const t = useKaslT();
  return (
    <>
      {/* 칸의 설명으로만 읽힌다: `hidden`이어도 aria-describedby가 가리키면 설명이 된다(가상 커서로 따로 읽히지 않는다) */}
      <span {...count.limitProps} hidden>
        {t('kasl.form.count.limit', { max: count.max })}
      </span>
      {count.overBy > 0 && (
        <FieldError id={count.overProps.id}>
          {t('kasl.form.count.over', { max: count.max, over: count.overBy })}
        </FieldError>
      )}
    </>
  );
}

export interface TextFieldProps
  extends
    FieldCommon,
    FieldHelpProps,
    FieldWidthProps,
    CharacterCountProps,
    Omit<
      InputHTMLAttributes<HTMLInputElement>,
      'value' | 'onChange' | 'required' | 'placeholder' | 'width'
    > {
  value: string;
  onChange: (value: string) => void;
  /**
   * 브라우저 자동 완성 (KWCAG 7.3.4). 이름·연락처·주소 칸에는 값을 준다(`name`, `email`, `tel` 등).
   * 자동 완성이 맞지 않는 칸(제목, 검색어)은 `off`. 빠뜨리지 않도록 필수다.
   */
  autoComplete: string;
  inputRef?: Ref<HTMLInputElement>;
  /**
   * 칸 밖에 있는 설명의 id(공백으로 여럿). 칸의 도움말·오류와 함께 `aria-describedby`에 잇는다. 여러 칸이 함께 쓰는 묶음의 설명이나
   * 남은 일 안내(예: "둘 가운데 하나는 입력")처럼 칸 하나의 도움말로 둘 수 없는 글에 쓴다
   */
  describedBy?: string | undefined;
}

/** 한 줄 입력 칸. `maxLength`를 주면 글자 수를 보인다(`characterCount`). */
export function TextField({
  label,
  help,
  moreHelp,
  basis,
  error,
  required,
  optional,
  value,
  onChange,
  inputRef,
  id,
  className = '',
  type = 'text',
  maxLength,
  characterCount = true,
  width,
  describedBy,
  ...rest
}: TextFieldProps) {
  const field = useField({ id, error, hasHelp: help !== undefined, required });
  const count = useCharacterCount({
    value,
    max: characterCount ? maxLength : undefined,
    controlId: field.controlProps.id,
  });
  const ref = useMergedRef<HTMLInputElement>(inputRef, count?.ref);
  const controlProps = withCount(field.controlProps, count);
  const describedByAll =
    [controlProps['aria-describedby'], describedBy]
      .filter((each) => each !== undefined && each !== '')
      .join(' ') || undefined;
  return (
    <FieldShell
      label={label}
      help={help}
      moreHelp={moreHelp}
      basis={basis}
      error={error}
      required={required ?? false}
      optional={optional ?? false}
      field={field}
      count={count}
      width={width}
    >
      <input
        {...rest}
        {...controlProps}
        aria-describedby={describedByAll}
        ref={ref}
        type={type}
        value={value}
        maxLength={count === null ? maxLength : undefined}
        data-kasl-too-long={count !== null && count.overBy > 0 ? '' : undefined}
        className={`${controlClass} ${className}`.trim()}
        onChange={(event) => {
          onChange(event.target.value);
        }}
      />
    </FieldShell>
  );
}

export interface TextAreaFieldProps
  extends
    FieldCommon,
    FieldHelpProps,
    FieldWidthProps,
    CharacterCountProps,
    Omit<
      TextareaHTMLAttributes<HTMLTextAreaElement>,
      'value' | 'onChange' | 'required' | 'placeholder'
    > {
  value: string;
  onChange: (value: string) => void;
  inputRef?: Ref<HTMLTextAreaElement>;
}

/** 여러 줄 입력 칸. `maxLength`를 주면 글자 수를 보인다(`characterCount`). */
export function TextAreaField({
  label,
  help,
  moreHelp,
  basis,
  error,
  required,
  optional,
  value,
  onChange,
  inputRef,
  id,
  className = '',
  rows = 4,
  maxLength,
  characterCount = true,
  width,
  ...rest
}: TextAreaFieldProps) {
  const field = useField({ id, error, hasHelp: help !== undefined, required });
  const count = useCharacterCount({
    value,
    max: characterCount ? maxLength : undefined,
    controlId: field.controlProps.id,
  });
  const ref = useMergedRef<HTMLTextAreaElement>(inputRef, count?.ref);
  return (
    <FieldShell
      label={label}
      help={help}
      moreHelp={moreHelp}
      basis={basis}
      error={error}
      required={required ?? false}
      optional={optional ?? false}
      field={field}
      count={count}
      width={width}
    >
      <textarea
        {...rest}
        {...withCount(field.controlProps, count)}
        ref={ref}
        rows={rows}
        value={value}
        maxLength={count === null ? maxLength : undefined}
        data-kasl-too-long={count !== null && count.overBy > 0 ? '' : undefined}
        className={`${controlClass} ${className}`.trim()}
        onChange={(event) => {
          onChange(event.target.value);
        }}
      />
    </FieldShell>
  );
}

export interface SelectOption {
  value: string;
  label: string;
  disabled?: boolean;
}

export interface SelectFieldProps extends FieldCommon, FieldHelpProps, FieldWidthProps {
  value: string;
  onChange: (value: string) => void;
  options: readonly SelectOption[];
  /** 칸(`role="combobox"`) 요소. 오류가 났을 때 초점을 옮길 자리다 */
  inputRef?: Ref<HTMLElement>;
  id?: string;
  /** 주면 같은 이름의 숨은 입력으로 값을 폼 전송에 싣는다 */
  name?: string;
  disabled?: boolean;
  /** 칸에 더할 클래스 */
  className?: string;
  /** 이 칸의 설명에 더 잇는 글의 id(같은 안내를 앞의 칸에 한 번만 보일 때) */
  describedBy?: string | undefined;
}

/**
 * 선택 칸: 고르기만 하는 콤보 상자 (APG Select-Only Combobox). 동작은 headless `SelectCombobox`, 모양은 토큰이다.
 * 칸은 다른 입력란과 같은 모양(`controlClass`)에 콤보 상자와 같은 꺾쇠(⌄ 20px)를 안쪽 끝에서 10px 들여 그리고,
 * 열린 목록은 콤보 상자의 자동 완성 목록과 같다(활성 항목은 세로 막대, 고른 항목은 굵은 글자와 ✓).
 * 고르는 것만으로 페이지를 옮기지 않는다. 옮겨야 하면 [이동] 버튼을 따로 둔다 (KWCAG 7.2.1).
 * 첫 선택지를 레이블 대신으로 쓰지 않는다 (7.3.2).
 */
export function SelectField({
  label,
  help,
  moreHelp,
  basis,
  error,
  required,
  optional,
  value,
  onChange,
  options,
  inputRef,
  id,
  name,
  disabled,
  className = '',
  width,
  describedBy,
}: SelectFieldProps) {
  const field = useField({ id, error, hasHelp: help !== undefined, required });
  const describedByAll =
    [field.controlProps['aria-describedby'], describedBy]
      .filter((each) => each !== undefined && each !== '')
      .join(' ') || undefined;
  const more = useMoreHelp(label, moreHelp);
  // 감싸는 상자 없이 SelectCombobox가 칸의 루트다: 필터 줄의 subgrid가 레이블·입력칸·설명 글·오류를 직계 자식으로 줄에 놓는다
  return (
    <SelectCombobox
      label={
        <>
          {label}
          <FieldMark required={required} optional={optional} />
        </>
      }
      labelAside={
        more.button === null ? null : (
          <>
            {more.button}
            {more.panel}
          </>
        )
      }
      options={options}
      value={value}
      onChange={onChange}
      id={field.controlProps.id}
      {...(name === undefined ? {} : { name })}
      {...(disabled === undefined ? {} : { disabled })}
      fieldProps={{
        'aria-required': field.controlProps.required,
        'aria-invalid': field.controlProps['aria-invalid'],
        'aria-describedby': describedByAll,
      }}
      {...(inputRef === undefined ? {} : { comboboxRef: inputRef })}
      chevron={<ChevronDownIcon />}
      indicator={<CheckIcon />}
      classNames={{
        root: `flex flex-col gap-1.5 ${fieldWidthClass(width)}`.trim(),
        label: `${labelClass} self-start`,
        labelRow: `${labelRowClass} gap-y-1.5`,
        combobox: `${selectControlClass} ${className}`.trim(),
        value: 'min-w-0',
        chevron: SELECT_CHEVRON_CLASS,
        listbox: POPUP_LISTBOX_CLASS,
        option: LISTBOX_OPTION_CLASS,
        indicator: LISTBOX_INDICATOR_CLASS,
      }}
    >
      {help !== undefined &&
        (basis === undefined ? (
          // 근거가 없으면 문단 하나: 필터 줄의 subgrid가 직계 자식으로 줄에 놓는다
          <p {...field.helpProps} className={helpClass}>
            {help}
          </p>
        ) : (
          <HelpRow
            label={label}
            help={help}
            helpId={field.helpProps.id}
            basis={basis}
            count={null}
          />
        ))}
      {error !== undefined && error !== '' && (
        <FieldError id={field.errorProps.id}>{error}</FieldError>
      )}
    </SelectCombobox>
  );
}

export interface CheckboxFieldProps
  extends
    Omit<FieldCommon, 'required'>,
    FieldHelpProps,
    Omit<InputHTMLAttributes<HTMLInputElement>, 'value' | 'onChange' | 'checked' | 'type'> {
  value: boolean;
  onChange: (value: boolean) => void;
  /** 반드시 체크해야 하는 칸(동의 등) */
  required?: boolean;
  inputRef?: Ref<HTMLInputElement>;
  /** (?)·관련 법령 버튼의 이름에 쓰는 짧은 이름. 레이블이 문장일 때 준다. 없으면 `label` */
  subject?: string | undefined;
  /**
   * 오류 문구를 이 칸 아래가 아니라 묶음의 끝에 둘 때 그 문구의 `id`. 주면 이 칸은 `error`를 그리지 않고 그 `id`를 가리킨다
   * (체크박스 묶음의 "하나 이상 선택" 오류가 첫 항목 바로 뒤에 끼지 않게, `CheckboxGroupError`와 함께 쓴다)
   */
  errorAt?: string;
  /**
   * `errorAt`을 준 묶음에서 이 항목이 오류를 화면 낭독기에 알릴지. 기본 참. 오류가 났을 때 초점을 옮길 항목 하나만 참으로 두고 나머지는
   * 끈다: 모두 알리면 같은 오류가 항목 수만큼 되풀이해 읽힌다. 끈 항목도 오류 모양은 같다
   */
  announceError?: boolean;
}

/** 체크박스 하나. 레이블 글자도 누르는 영역이다. */
export function CheckboxField({
  label,
  help,
  moreHelp,
  basis,
  error,
  required,
  optional,
  value,
  onChange,
  inputRef,
  id,
  errorAt,
  announceError = true,
  subject = label,
  className = '',
  ...rest
}: CheckboxFieldProps) {
  const field = useField({ id, error, hasHelp: help !== undefined, required });
  const more = useMoreHelp(subject, moreHelp);
  const invalid = field.controlProps['aria-invalid'] === true;
  const inGroup =
    errorAt === undefined ? {} : groupedErrorProps(invalid ? errorAt : undefined, announceError);
  const describedBy = [inGroup['aria-describedby'], help === undefined ? null : field.helpProps.id]
    .filter((each) => typeof each === 'string')
    .join(' ');
  const controlProps =
    errorAt === undefined
      ? field.controlProps
      : {
          id: field.controlProps.id,
          required: field.controlProps.required,
          ...inGroup,
          'aria-describedby': describedBy === '' ? undefined : describedBy,
        };
  return (
    <div className="flex flex-col gap-1.5" data-kasl-field="">
      <div className="flex min-h-6 items-start gap-2">
        <input
          {...rest}
          {...controlProps}
          ref={inputRef}
          type="checkbox"
          checked={value}
          className={`${checkClass} ${className}`.trim()}
          onChange={(event) => {
            onChange(event.target.checked);
          }}
        />
        <label {...field.labelProps} className="text-text">
          {label}
          <FieldMark required={required} optional={optional} />
        </label>
        {/* 버튼(32px)이 글줄(24px)보다 높다: 넘치는 만큼 당겨 첫 글줄의 가운데에 맞춘다 */}
        {more.button !== null && <span className="-my-1 inline-flex shrink-0">{more.button}</span>}
      </div>
      {more.panel}
      <HelpRow label={subject} help={help} helpId={field.helpProps.id} basis={basis} count={null} />
      {errorAt === undefined && error !== undefined && error !== '' && (
        <FieldError id={field.errorProps.id}>{error}</FieldError>
      )}
    </div>
  );
}

/**
 * 체크박스 묶음(`fieldset`)의 끝에 두는 오류 문구. 모든 항목에 `error`·`errorAt={id}`를 주면 항목마다 오류 모양이 된다. 초점을 옮길 항목을
 * 뺀 나머지에는 `announceError={false}`를 준다: 오류가 한 번만 읽힌다.
 * 오류가 없으면 그리지 않는다.
 */
export function CheckboxGroupError({ id, error }: { id: string; error: string | undefined }) {
  if (error === undefined || error === '') return null;
  return <FieldError id={id}>{error}</FieldError>;
}

export interface CheckboxChoiceFieldProps extends Omit<FieldCommon, 'help'>, FieldHelpProps {
  /** 고른 선택지. 아무것도 고르지 않았으면 빈 문자열 */
  value: string;
  /** 체크하면 그 선택지, 체크를 해제하면 빈 문자열을 준다 */
  onChange: (value: string) => void;
  options: readonly { value: string; label: string }[];
  /** 묶음 이름과 선택지 사이에 늘 보이는 설명. 하나만 고를 수 있다는 것을 여기에 적는다: 모양이 체크박스라 글이 없으면 알 수 없다 */
  lead: ReactNode;
  /** 고른(없으면 첫) 체크박스에 준다. 오류가 났을 때 초점을 옮길 자리다 */
  inputRef?: Ref<HTMLInputElement>;
}

/**
 * 하나만 고르거나 아무것도 고르지 않을 수 있는 체크박스 묶음. 하나를 체크하면 다른 것은 해제되고, 체크한 것을 다시 누르면 비워진다.
 * 잘못 누른 확인을 거둘 수 있어야 하는 자리에만 쓴다. 꼭 하나를 고르는 질문은 `RadioGroupField`다.
 * 보조기술은 다른 체크박스가 해제된 것을 스스로 알리지 않으므로, 쓰는 화면이 `announce`로 알린다.
 */
export function CheckboxChoiceField({
  label,
  moreHelp,
  basis,
  error,
  required,
  optional,
  value,
  onChange,
  options,
  lead,
  inputRef,
}: CheckboxChoiceFieldProps) {
  const more = useMoreHelp(label, moreHelp);
  const baseId = useId();
  const leadId = `${baseId}-lead`;
  const errorId = `${baseId}-error`;
  const hasError = error !== undefined && error !== '';
  const refIndex = Math.max(
    options.findIndex((option) => option.value === value),
    0,
  );
  return (
    <div
      role="group"
      aria-labelledby={`${baseId}-legend`}
      aria-describedby={leadId}
      className="flex flex-col gap-1.5"
    >
      <div className="flex min-h-6 flex-wrap items-center gap-x-1">
        <div id={`${baseId}-legend`} className={labelClass}>
          {label}
          <FieldMark required={required} optional={optional} />
        </div>
        {more.button}
      </div>
      {more.panel}
      <HelpRow label={label} help={lead} helpId={leadId} basis={basis} count={null} />
      {options.map((option, index) => (
        // group 역할은 필수·오류 상태를 받지 않아 오류는 초점을 옮길 체크박스 하나가 알린다
        <CheckboxField
          key={option.value}
          label={option.label}
          value={option.value === value}
          error={error}
          errorAt={errorId}
          announceError={index === refIndex}
          {...(index === refIndex && inputRef !== undefined ? { inputRef } : {})}
          onChange={(checked) => {
            onChange(checked ? option.value : '');
          }}
        />
      ))}
      {hasError && <FieldError id={errorId}>{error}</FieldError>}
    </div>
  );
}

export interface RadioOption {
  value: string;
  label: string;
  /** 선택지 아래의 글. 줄바꿈(`\n`)은 그대로 줄을 나눈다. 고를 수 없는 선택지(`disabled`)면 고를 수 없는 이유다 */
  help?: string;
  /**
   * 고를 수 없다. 이유(`help`)가 있으면 초점은 가고(`aria-disabled`) 고르지는 못하며 이유가 함께 읽힌다.
   * 이유가 없으면 초점도 가지 않는다(`disabled`)
   */
  disabled?: boolean;
}

export interface RadioGroupFieldProps extends FieldCommon, FieldHelpProps {
  /** 같은 묶음의 라디오가 함께 쓰는 이름 */
  name: string;
  value: string;
  onChange: (value: string) => void;
  options: readonly RadioOption[];
  /** 고른(없으면 첫) 라디오에 준다. 오류가 났을 때 초점을 옮길 자리다 */
  inputRef?: Ref<HTMLInputElement>;
  /**
   * 선택지를 한 줄에 잇는다(좁으면 다음 줄로 넘어간다). 도움말이 없는 짧은 선택지 몇 개에만 쓴다(예: 맡는 사람 고르기). 읽는 차례와 화살표 키
   * 이동은 세로 배치와 같다
   */
  inline?: boolean;
  /**
   * 묶음 이름과 선택지 사이에 늘 보이는 설명. 무엇을 왜 묻는지처럼 고르기 전에 읽어야 하는 글에 쓴다(`help`는 선택지 아래). 있으면
   * 관련 법령 버튼(`basis`)도 이 설명의 끝에 둔다
   */
  lead?: ReactNode;
  /** (?)·관련 법령 버튼의 이름에 쓰는 짧은 이름. 묶음 이름이 긴 질문문일 때 준다. 없으면 `label` */
  subject?: string | undefined;
  /** 묶음의 이름 앞에 함께 읽을 요소의 id. 같은 이름의 묶음이 행마다 있을 때 행 이름을 준다 */
  within?: string | undefined;
  className?: string;
}

/**
 * 라디오 묶음. `radiogroup` 역할로 묶어 묶음의 이름, 필수, 오류가 선택지와 함께 읽히게 한다.
 * 화살표 키로 고르는 것은 브라우저 기본 동작이다.
 */
export function RadioGroupField({
  label,
  help,
  moreHelp,
  basis,
  error,
  required,
  optional,
  name,
  value,
  onChange,
  options,
  inputRef,
  inline = false,
  lead,
  subject = label,
  within,
  className = '',
}: RadioGroupFieldProps) {
  const more = useMoreHelp(subject, moreHelp);
  const baseId = useId();
  const helpId = `${baseId}-help`;
  const leadId = `${baseId}-lead`;
  const errorId = `${baseId}-error`;
  const hasError = error !== undefined && error !== '';
  const describedBy = [
    hasError ? errorId : null,
    lead === undefined ? null : leadId,
    help === undefined ? null : helpId,
  ]
    .filter((item) => item !== null)
    .join(' ');
  const refIndex = Math.max(
    options.findIndex((option) => option.value === value),
    0,
  );
  return (
    <div
      // 묶음 전체의 필수·오류 상태를 알리려면 radiogroup 역할이 필요하다(fieldset의 group은 받지 않는다)
      role="radiogroup"
      aria-labelledby={within === undefined ? `${baseId}-legend` : `${within} ${baseId}-legend`}
      className={`flex flex-col gap-1.5 ${className}`.trim()}
      aria-describedby={describedBy === '' ? undefined : describedBy}
      aria-required={required === true ? true : undefined}
      aria-invalid={hasError ? true : undefined}
    >
      <div className="flex min-h-6 flex-wrap items-center gap-x-1">
        <div id={`${baseId}-legend`} className={labelClass}>
          {label}
          <FieldMark required={required} optional={optional} />
        </div>
        {more.button}
      </div>
      {more.panel}
      {lead !== undefined && (
        <HelpRow label={subject} help={lead} helpId={leadId} basis={basis} count={null} />
      )}
      {wrapOptions(
        inline,
        options.map((option, index) => {
          const optionId = `${baseId}-${index}`;
          // 이유가 있는 고를 수 없는 선택지: 키보드·화면 낭독 사용자도 선택지와 이유를 만나게 초점은 둔다
          const explained = option.disabled === true && option.help !== undefined;
          return (
            <div key={option.value} className="flex min-h-6 items-start gap-2">
              <input
                ref={index === refIndex ? inputRef : undefined}
                type="radio"
                id={optionId}
                name={name}
                value={option.value}
                checked={option.value === value}
                disabled={option.disabled === true && !explained}
                aria-disabled={explained ? true : undefined}
                aria-describedby={option.help === undefined ? undefined : `${optionId}-help`}
                className={checkClass}
                onClick={
                  explained
                    ? (event) => {
                        // 누르기·Space·화살표 키로 체크되는 것을 되돌린다
                        event.preventDefault();
                      }
                    : undefined
                }
                onChange={() => {
                  if (!explained) {
                    onChange(option.value);
                  }
                }}
              />
              <div className="flex flex-col">
                <label htmlFor={optionId} className="text-text">
                  {option.label}
                </label>
                {option.help !== undefined && (
                  <span id={`${optionId}-help`} className={`${helpClass} whitespace-pre-line`}>
                    {option.help}
                  </span>
                )}
              </div>
            </div>
          );
        }),
      )}
      <HelpRow
        label={subject}
        help={help}
        helpId={helpId}
        basis={lead === undefined ? basis : undefined}
        count={null}
      />
      {hasError && <FieldError id={errorId}>{error}</FieldError>}
    </div>
  );
}

/** 한 줄에 잇는 라디오 선택지의 묶음(`inline`). 세로 배치면 그대로 둔다 */
function wrapOptions(inline: boolean, items: ReactNode[]): ReactNode {
  return inline ? <div className="flex flex-wrap gap-x-6 gap-y-1.5">{items}</div> : items;
}

export interface SwitchFieldProps
  extends
    Omit<FieldCommon, 'required' | 'error' | 'optional'>,
    FieldHelpProps,
    Omit<
      InputHTMLAttributes<HTMLInputElement>,
      'value' | 'onChange' | 'checked' | 'type' | 'role'
    > {
  value: boolean;
  onChange: (value: boolean) => void;
  inputRef?: Ref<HTMLInputElement>;
}

/**
 * 스위치: 누르면 **바로** 적용되는 켬·끔 설정에 쓴다. 저장 버튼을 눌러야 적용되는 값은 체크박스를 쓴다.
 * 체크박스에 `role="switch"`를 준 것이라 Space로 바꾸고 레이블을 눌러도 바뀐다.
 * 상태는 색만이 아니라 손잡이의 위치와 "켬"·"끔" 글자로 보인다 (KWCAG 5.4.1).
 * 켜짐은 채움 토큰(`primary-fill`)에 흰 손잡이다(어두운 테마에서도 흰 손잡이가 3:1).
 * 마우스를 올리면(레이블 위에서도) 체크박스처럼 둘레에 옅은 판이 보인다(`kasl-switch`, `controls.css`).
 */
export function SwitchField({
  label,
  help,
  moreHelp,
  basis,
  value,
  onChange,
  inputRef,
  id,
  className = '',
  ...rest
}: SwitchFieldProps) {
  const t = useKaslT();
  const field = useField({ id, hasHelp: help !== undefined });
  const more = useMoreHelp(label, moreHelp);
  return (
    <div className="flex flex-col gap-1.5" data-kasl-field="">
      <div className="flex min-h-6 flex-wrap items-center gap-2">
        <input
          {...rest}
          id={field.controlProps.id}
          aria-describedby={field.controlProps['aria-describedby']}
          ref={inputRef}
          type="checkbox"
          role="switch"
          checked={value}
          className={`kasl-switch border-line-strong bg-surface before:bg-line-strong checked:border-primary-fill checked:bg-primary-fill checked:before:bg-on-primary-fill relative h-6 w-11 shrink-0 cursor-pointer appearance-none rounded-full border-2 before:absolute before:top-0.5 before:left-0.5 before:size-4 before:rounded-full checked:before:left-5.5 motion-safe:before:transition-all print:checked:border-current ${className}`.trim()}
          onChange={(event) => {
            onChange(event.target.checked);
          }}
        />
        <label {...field.labelProps} className="text-text">
          {label}
        </label>
        <span aria-hidden="true" className="text-text-muted font-medium">
          {value ? t('kasl.switch.on') : t('kasl.switch.off')}
        </span>
        {more.button}
      </div>
      {more.panel}
      <HelpRow label={label} help={help} helpId={field.helpProps.id} basis={basis} count={null} />
    </div>
  );
}
