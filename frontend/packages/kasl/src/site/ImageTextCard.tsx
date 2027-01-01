import { type ReactNode, useId, useLayoutEffect, useRef } from 'react';
import { focusByCode } from '../headless/a11y/focus.tsx';
import { EARLY_PRESS } from '../headless/early-press.ts';
import { useKaslT } from '../i18n/react.tsx';

/** 팝업존 카드에서 이미지 내용을 글로 보는 버튼과, 카드를 덮는 글의 모양. 주지 않으면 `public.css`의 `kasl-image-text-*` 모양이다 */
export interface ImageTextClassNames {
  /** 이미지 오른쪽 아래의 "글로 보기" 버튼. 놓이는 자리는 부품이 정한다 */
  button?: string;
  /** 카드를 덮는 상자 */
  panel?: string;
  /** 상자의 "닫기" 버튼 */
  close?: string;
  /** 이미지 내용을 옮긴 글 */
  text?: string;
}

/** 카드(감싼 요소)에 붙는 표시. `public.css`가 덮는 상자와 버튼의 기준으로 쓴다 */
export const IMAGE_TEXT_CARD = { 'data-kasl-popup-card': '' };

/** 이미지 상자 안에서 그림이 그려지지 않는 여백(한쪽). 자르지 않고 통째로 보이는 이미지(`object-fit: contain`)는 양옆이나 위아래가 빈다 */
function blankAround(image: HTMLImageElement, box: DOMRect): { x: number; y: number } {
  const width = image.naturalWidth || image.width;
  const height = image.naturalHeight || image.height;
  if (getComputedStyle(image).objectFit !== 'contain' || width === 0 || height === 0) {
    return { x: 0, y: 0 };
  }
  const scale = Math.min(box.width / width, box.height / height);
  return { x: (box.width - width * scale) / 2, y: (box.height - height * scale) / 2 };
}

/**
 * 그림의 오른쪽 아래 끝을 카드의 스타일에 알린다. 버튼을 이미지 위에 놓으려면 이미지를 감싸야 하는데, 이미지는 카드의 링크 안에 있고 버튼은 링크 밖에
 * 있어야 한다. 링크의 이름과 사이트가 정한 링크의 모양을 바꾸지 않으려고 자리를 재서 놓는다. 재기 전에는 버튼이 링크 아래에 놓인다
 */
function useImageEnd(card: () => HTMLElement | null) {
  useLayoutEffect(() => {
    const element = card();
    const image = element?.querySelector('img') ?? null;
    if (element === null || image === null) return undefined;
    const measure = () => {
      const box = image.getBoundingClientRect();
      // 감춘 카드(display: none)와 배치를 계산하지 않는 환경
      if (box.height === 0) return;
      const card = element.getBoundingClientRect();
      const blank = blankAround(image, box);
      const bottom = box.bottom - blank.y - card.top - element.clientTop;
      const right = card.right - (box.right - blank.x) - element.clientLeft;
      element.style.setProperty('--kasl-image-end', `${String(bottom)}px`);
      element.style.setProperty('--kasl-image-right', `${String(right)}px`);
      element.setAttribute('data-kasl-image-measured', '');
    };
    measure();
    if (typeof ResizeObserver === 'undefined') return undefined;
    const observer = new ResizeObserver(measure);
    observer.observe(image);
    observer.observe(element);
    // 그림의 비율은 파일을 받은 뒤에 정확하다
    image.addEventListener('load', measure);
    return () => {
      observer.disconnect();
      image.removeEventListener('load', measure);
    };
    // 카드와 이미지는 이 부품이 놓인 동안 같은 요소다
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);
}

/**
 * 글자나 도표가 있는 이미지의 카드: 이미지 위의 "글로 보기" 버튼을 누르면 옮긴 글이 카드를 덮는다. 카드의 상자 안에서 열리므로 아래 내용이
 * 밀리지 않고, 긴 글은 그 안에서 스크롤한다 (WCAG 1.4.5·1.4.10).
 *
 * 열면 덮은 상자로 초점을 옮긴다: 키보드로 바로 스크롤할 수 있고, 가려진 링크와 버튼은 `inert`라 초점이 가지 않는다 (WCAG 2.4.11).
 * 모달이 아니다: 페이지의 나머지와 정지·이전·다음 버튼은 계속 쓸 수 있다. Esc나 [닫기]로 닫으면 연 버튼으로 초점이 돌아간다.
 */
export function ImageTextCard({
  children,
  text,
  open,
  onOpenChange,
  classNames = {},
}: {
  /** 카드의 링크(이미지, 제목, 글) */
  children: ReactNode;
  text: string;
  open: boolean;
  onOpenChange: (open: boolean) => void;
  classNames?: ImageTextClassNames | undefined;
}) {
  const t = useKaslT();
  const coveredRef = useRef<HTMLDivElement>(null);
  const buttonRef = useRef<HTMLButtonElement>(null);
  const panelRef = useRef<HTMLDivElement>(null);
  const panelId = useId();
  /** 이 부품 안에서 닫았는지. 이전·다음으로 카드가 바뀌어 닫혔으면 초점은 누른 버튼에 그대로 둔다 */
  const returnFocus = useRef(false);
  useImageEnd(() => coveredRef.current?.parentElement ?? null);

  useLayoutEffect(() => {
    if (open) {
      returnFocus.current = false;
      if (panelRef.current !== null) {
        panelRef.current.scrollTop = 0;
        focusByCode(panelRef.current);
      }
    } else if (returnFocus.current) {
      returnFocus.current = false;
      if (buttonRef.current !== null) focusByCode(buttonRef.current);
    }
  }, [open]);

  const close = () => {
    returnFocus.current = true;
    onOpenChange(false);
  };

  return (
    <>
      {/* 배치에는 없는 것과 같은 묶음이다. 링크를 그리는 함수(`renderLink`)가 속성을 넘기지 않아도 가려진 것 모두에 `inert`가 적용된다 */}
      <div ref={coveredRef} style={{ display: 'contents' }} inert={open}>
        {children}
        <button
          ref={buttonRef}
          type="button"
          aria-expanded={open}
          aria-controls={panelId}
          // 이름은 보이는 글을 포함한다 (WCAG 2.5.3)
          aria-label={t('kasl.image.longDescription')}
          className={classNames.button ?? 'kasl-image-text-button'}
          data-kasl-image-text-button=""
          {...EARLY_PRESS}
          onClick={() => {
            onOpenChange(true);
          }}
        >
          {t('kasl.image.asText')}
        </button>
      </div>
      {/* eslint-disable-next-line jsx-a11y/no-noninteractive-element-interactions -- 상자와 [닫기]에서 올라온 Esc만 처리한다 */}
      <div
        ref={panelRef}
        id={panelId}
        role="dialog"
        aria-label={t('kasl.image.textTitle')}
        tabIndex={-1}
        hidden={!open}
        className={classNames.panel ?? 'kasl-image-text-panel'}
        data-kasl-image-text-panel=""
        onKeyDown={(event) => {
          if (event.key !== 'Escape') return;
          event.preventDefault();
          event.stopPropagation();
          close();
        }}
      >
        <button
          type="button"
          className={classNames.close ?? 'kasl-image-text-close'}
          data-kasl-image-text-close=""
          onClick={close}
        >
          {t('kasl.dialog.close')}
        </button>
        <p className={classNames.text} data-kasl-text-alternative="">
          {text}
        </p>
      </div>
    </>
  );
}
