import { type ReactNode, useEffect, useRef } from 'react';
import { announce } from '../headless/a11y/live-region.tsx';
import { VisuallyHidden } from '../headless/a11y/VisuallyHidden.tsx';
import { useKaslT } from '../i18n/react.tsx';
import { IconButton } from './Button.tsx';
import { CloseIcon } from './icons.tsx';
import { TONE_ICON, TONE_SURFACE_CLASS, TONE_TEXT_CLASS, type Tone } from './tone.ts';

export type NoticeTone = Exclude<Tone, 'neutral'>;

/**
 * 알림 상자의 틀: 색조의 바탕과 테두리 한 줄, 안의 글은 보통 글자 색이고 아이콘(`ToneIcon`)과 글이 나란히 선다.
 * 관리자·공개 화면의 한 원천이다: `Notice`와 공개 화면 모듈의 기본 `classNames.alert`·`notice`가 이 값을 쓴다.
 * 글이 한 덩어리가 아니면(제목 + 목록 등) 아이콘 다음에 묶음 하나(`min-w-0 flex-1`)로 감싼다.
 */
export function noticeClass(tone: NoticeTone): string {
  return `rounded-card text-text flex items-start gap-3 border p-3 ${TONE_SURFACE_CLASS[tone]}`;
}

/** 알림 상자 안에서 아이콘 옆의 글 묶음(문단 여럿, 버튼이 함께 드는 상자) */
export const NOTICE_BODY_CLASS = 'flex min-w-0 flex-1 flex-col items-start gap-2';

/**
 * 알림 상자의 색조 아이콘(장식). 색조마다 모양이 달라 색을 구별하지 못해도 뜻을 안다(KWCAG 5.4.1). 색은 색조의 글자 색이다.
 * 상자의 첫 자식으로 둔다.
 */
export function ToneIcon({ tone }: { tone: NoticeTone }) {
  const Icon = TONE_ICON[tone];
  return <Icon className={`mt-0.5 size-6 shrink-0 ${TONE_TEXT_CLASS[tone]}`} />;
}

const TONE_LABEL = {
  info: 'kasl.tone.info',
  success: 'kasl.tone.success',
  warning: 'kasl.tone.warning',
  danger: 'kasl.tone.error',
} as const;

export interface NoticeProps {
  tone?: NoticeTone;
  /** 굵게 보이는 한 줄 제목 */
  title?: string;
  children: ReactNode;
  /** 주면 닫기 버튼을 그린다 */
  onDismiss?: () => void;
  /** 알림 아래의 동작(링크, 버튼) */
  actions?: ReactNode;
}

/**
 * 화면 안의 알림 상자 (관리자·공개 화면 공용). 처음부터 배치 안에 있고 내용을 덮지 않는다.
 * 색조의 뜻은 아이콘 모양과 화면 낭독기용 글자("오류:", "주의:")로도 전한다 (KWCAG 5.4.1).
 * 이 상자는 스스로 읽히지 않는다. 나중에 나타나거나 바뀌어 읽혀야 하는 알림은 `Alert`를 쓴다.
 * 관리자 화면에서는 `@isaacwell/kasl/admin`의 `Notice`로도 가져온다(같은 부품).
 *
 * 사람 확인(국내 화면 낭독기): 가상 커서로 상자에 닿으면 "오류: 제목 내용" 순서로 읽히는지, 닫기 버튼의 이름이 읽히는지.
 */
export function Notice({ tone = 'info', title, children, onDismiss, actions }: NoticeProps) {
  const t = useKaslT();
  return (
    <div className={noticeClass(tone)} data-kasl-notice="">
      <ToneIcon tone={tone} />
      <div className="text-text flex min-w-0 flex-1 flex-col gap-1">
        {/* 알림 상자의 글(색조 이름 + 제목 + 내용). `Alert`가 이 글을 알림 영역으로 보낸다 */}
        {/* 내용에 목록(<ul>) 같은 블록이 올 수 있어 <p>가 아니라 <div>로 감싼다 */}
        <div data-kasl-notice-message="">
          <VisuallyHidden>{`${t(TONE_LABEL[tone])}: `}</VisuallyHidden>
          {title !== undefined && <strong className="block">{title}</strong>}
          {children}
        </div>
        {actions !== undefined && <div className="flex flex-wrap gap-2">{actions}</div>}
      </div>
      {onDismiss !== undefined && (
        <IconButton
          label={t('kasl.notice.dismiss')}
          size="sm"
          className="text-text"
          onClick={onDismiss}
        >
          <CloseIcon />
        </IconButton>
      )}
    </div>
  );
}

export type AlertProps = NoticeProps;

/**
 * 알림 (APG Alert): 나타나거나 내용이 바뀌면 초점을 옮기지 않고 화면 낭독기가 읽는 알림 상자.
 * 신청 결과, 입력 시간 초과 안내처럼 **화면이 바뀐 뒤에 생기는** 알림에 쓴다. 처음부터 있는 안내는 `Notice`다.
 *
 * - `role="alert"` 요소를 새로 끼우지 않는다. 상자의 글을 화면의 알림 영역 하나(`announce`, `LiveRegion`)로 보낸다.
 *   상자마다 `aria-live`를 두면 언제 생겼는지에 따라 읽히지 않거나 두 번 읽힌다.
 * - 오류(`danger`)는 바로(`assertive`), 나머지는 읽던 것을 마친 뒤(`polite`) 읽힌다. 관리자 화면의 `useNotify`와 같은 규칙이다.
 * - 저절로 사라지지 않는다(KWCAG 6.2.1). 닫기 버튼(`onDismiss`)이나 화면 이동으로만 사라진다.
 * - 같은 글로 다시 그려져도 한 번만 읽힌다. 글이 바뀌면 다시 읽힌다.
 *
 * 사람 확인(국내 화면 낭독기): 나타날 때 "오류: …"처럼 색조 이름과 함께 한 번 읽히는지, 초점이 그대로인지,
 * 가상 커서로 상자에 닿아 다시 읽을 수 있는지.
 */
export function Alert(props: AlertProps) {
  const rootRef = useRef<HTMLDivElement>(null);
  const announced = useRef('');
  const tone = props.tone ?? 'info';

  useEffect(() => {
    const message = rootRef.current?.querySelector('[data-kasl-notice-message]');
    // 색조 이름, 제목, 내용을 띄어 읽게 한다(제목은 줄을 바꿔 보이지만 textContent로는 붙는다)
    const text = [...(message?.childNodes ?? [])]
      .map((node) => node.textContent?.trim() ?? '')
      .filter((part) => part !== '')
      .join(' ');
    if (text === '' || text === announced.current) return;
    announced.current = text;
    announce(text, tone === 'danger' ? 'assertive' : 'polite');
  });

  return (
    <div ref={rootRef} data-kasl-alert="">
      <Notice {...props} />
    </div>
  );
}
