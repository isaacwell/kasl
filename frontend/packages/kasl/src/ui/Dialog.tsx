import type { ReactNode, Ref, RefObject } from 'react';
import { Dialog as HeadlessDialog, DialogDescription, DialogTitle } from '../headless/Dialog.tsx';
import { useKaslT } from '../i18n/react.tsx';
import { IconButton } from './Button.tsx';
import { CloseIcon } from './icons.tsx';

/**
 * 대화상자의 바탕 막과 판. 관리자 `Dialog`와 공개 화면 모듈의 기본 `classNames.dialogBackdrop`·`dialog`가 함께 쓴다.
 * 바탕 막은 `backdrop` 토큰(두 토큰 파일이 정의한다)이라 테마마다 맞는 어둡기다.
 */
export const DIALOG_BACKDROP_CLASS =
  'bg-backdrop fixed inset-0 z-50 flex items-center justify-center p-4';
export const DIALOG_PANEL_CLASS =
  'bg-surface text-text rounded-card border-line-strong flex max-h-full w-full max-w-lg flex-col gap-4 overflow-auto border p-6 shadow-xl';
/** 표를 담는 넓은 대화상자. 창이 좁으면 창 폭을 따른다 */
const DIALOG_WIDE_PANEL_CLASS = DIALOG_PANEL_CLASS.replace('max-w-lg', 'max-w-5xl');
/** 대화상자 제목 */
export const DIALOG_TITLE_CLASS = 'text-xl font-bold';
/** 대화상자의 버튼 줄: [취소]가 앞, 확인이 뒤이고 둘을 잘못 누르지 않게 양 끝으로 떨어뜨린다. 좁으면 확인이 아래 줄로 간다 */
export const DIALOG_ACTIONS_CLASS = 'flex flex-wrap justify-between gap-3';

/**
 * 읽을 내용이 긴 확인 대화상자의 버튼 줄: 대화상자의 아래에 붙어 있어, 첫 초점이 [취소]여도 내용이 끝까지 내려가지 않고 제목부터 보인다.
 * 위의 선은 아래에 읽을 내용이 더 있을 수 있음을 알린다.
 * 붙는 자리는 대화상자의 안쪽 여백만큼 위로 셈하므로 그만큼 내려, 버튼 아래로 내용이 비치지 않게 한다.
 * 창이 낮으면(확대한 화면) 붙이지 않는다: 버튼이 내용을 가린다
 */
const PINNED_ACTIONS_CLASS =
  'bg-surface border-line border-t [@media(min-height:30rem)]:sticky [@media(min-height:30rem)]:-bottom-6 -mb-6 pt-3 pb-6';

/**
 * 스크롤의 아래 여백: Tab으로 옮긴 입력란이 붙인 버튼 줄에 가리지 않는다 (KWCAG 6.1.2). 여러 줄 칸은 요소가 아니라 커서 자리를
 * 보이게 스크롤하므로(WebKit) 요소마다의 `scroll-margin`으로는 되지 않는다. 그래서 버튼 줄(약 6rem)에 커서 줄 아래로 남는 다섯 줄 칸의
 * 높이를 더한 값이다
 */
const PINNED_PANEL_CLASS = '[@media(min-height:30rem)]:scroll-pb-52';

/**
 * 낮은 창에서도 붙이는 버튼 줄(`pinFooter="low"`). 200% 확대한 노트북 화면(높이 360~400px)까지 붙이고, 400% 확대(높이 256px)처럼
 * 20rem보다 낮으면 붙이지 않는다. 여러 줄 칸이 없는 대화상자에서만 쓰므로 스크롤의 아래 여백은 버튼 줄의 높이면 된다
 */
const LOW_PINNED_ACTIONS_CLASS =
  'bg-surface border-line border-t [@media(min-height:20rem)]:sticky [@media(min-height:20rem)]:-bottom-6 -mb-6 pt-3 pb-6';
const LOW_PINNED_PANEL_CLASS = '[@media(min-height:20rem)]:scroll-pb-32';

export interface DialogProps {
  open: boolean;
  onClose: () => void;
  title: string;
  /** 제목 다음에 읽히는 설명 */
  description?: ReactNode;
  /** `alertdialog`는 바로 답해야 하는 경고다. 닫기(X) 버튼을 그리지 않고 바깥을 눌러도 닫히지 않는다 */
  role?: 'dialog' | 'alertdialog';
  initialFocus?: RefObject<HTMLElement | null>;
  /**
   * 제목 요소. 열린 채로 내용이 바뀌는 대화상자(여러 걸음으로 나눈 대화상자)가 바뀐 내용의 제목으로 초점을 옮길 때 준다:
   * 누른 버튼이 사라져 초점을 잃지 않고, 무엇으로 바뀌었는지 읽힌다
   */
  titleRef?: Ref<HTMLHeadingElement>;
  /** Esc로 닫을지. 기본 true */
  closeOnEscape?: boolean;
  /** 열려 있는 동안 뒤 화면을 완전히 숨길지. 기본 false. 입력하던 내용은 닫으면 그대로 보인다 */
  hidesPage?: boolean;
  children?: ReactNode;
  /** 아래쪽 버튼 줄 */
  footer?: ReactNode;
  /**
   * 내용이 길어 스크롤될 때 버튼 줄을 대화상자의 아래에 붙여 둘지. 첫 초점이 버튼 줄의 [취소]인 대화상자에 쓴다: 붙이지 않으면
   * 초점을 따라 맨 아래까지 내려가 제목과 첫 안내가 보이지 않는다. 높이가 30rem보다 낮은 창에서는 붙이지 않는다. `low`는 200% 확대한
   * 화면(높이 20rem까지)에서도 붙인다: 카드로 길게 쌓이는 표에서 고르고 바로 확인을 누르는 대화상자에 쓴다
   */
  pinFooter?: boolean | 'low';
  /** 폭. 기본 `md`. `wide`는 표에서 비교해 고르는 대화상자(대상 찾기)에 쓴다 */
  size?: 'md' | 'wide';
}

/**
 * 대화상자 (APG Dialog (Modal), Alert Dialog). 동작은 headless `Dialog`, 모양은 토큰이다.
 * 관리자 화면에서는 `AdminDialog`라는 이름으로도 가져온다.
 *
 * - 사용자가 버튼을 눌러 열 때만 쓴다. 페이지를 열 때 저절로 띄우지 않는다 (KWCAG 7.2.1).
 * - 열리면 초점이 안으로, 닫으면 연 버튼으로 돌아간다. 닫기 버튼과 Esc로 닫는다 (6.1.2).
 */
export function Dialog({
  open,
  onClose,
  title,
  description,
  role = 'dialog',
  initialFocus,
  titleRef,
  closeOnEscape = true,
  hidesPage = false,
  children,
  footer,
  pinFooter = false,
  size = 'md',
}: DialogProps) {
  const t = useKaslT();
  const panelClass = size === 'wide' ? DIALOG_WIDE_PANEL_CLASS : DIALOG_PANEL_CLASS;
  return (
    <HeadlessDialog
      open={open}
      onClose={onClose}
      role={role}
      closeOnEscape={closeOnEscape}
      hidesPage={hidesPage}
      className={
        pinFooter === false
          ? panelClass
          : `${panelClass} ${pinFooter === 'low' ? LOW_PINNED_PANEL_CLASS : PINNED_PANEL_CLASS}`
      }
      backdropClassName={DIALOG_BACKDROP_CLASS}
      {...(initialFocus === undefined ? {} : { initialFocus })}
    >
      <div className="flex items-start justify-between gap-4">
        <DialogTitle
          className={DIALOG_TITLE_CLASS}
          {...(titleRef === undefined ? {} : { ref: titleRef, tabIndex: -1 })}
        >
          {title}
        </DialogTitle>
        {role === 'dialog' && (
          <IconButton
            label={t('kasl.dialog.close')}
            size="sm"
            className="text-text"
            onClick={onClose}
          >
            <CloseIcon />
          </IconButton>
        )}
      </div>
      {description !== undefined && <DialogDescription>{description}</DialogDescription>}
      {children}
      {footer !== undefined && (
        <div
          data-kasl-dialog-actions=""
          className={
            pinFooter === false
              ? DIALOG_ACTIONS_CLASS
              : `${DIALOG_ACTIONS_CLASS} ${pinFooter === 'low' ? LOW_PINNED_ACTIONS_CLASS : PINNED_ACTIONS_CLASS}`
          }
        >
          {footer}
        </div>
      )}
    </HeadlessDialog>
  );
}
