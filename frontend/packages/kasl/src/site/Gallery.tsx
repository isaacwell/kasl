import { type KeyboardEvent, type PointerEvent, type ReactNode, useRef, useState } from 'react';
import { useKaslT } from '../i18n/react.tsx';
import { Dialog, DialogTitle } from '../headless/Dialog.tsx';
import type { PublicImage } from '../headless/Image.tsx';
import { Image } from './Image.tsx';

const SWIPE_DISTANCE = 40;

export interface GalleryItem {
  id: string | number;
  image: PublicImage;
  /** 사진 아래에 보이는 설명 */
  caption?: string;
}

export interface GalleryClassNames {
  list?: string;
  item?: string;
  /** 작은 사진을 감싼 버튼 */
  thumbnail?: string;
  thumbnailImage?: string;
  backdrop?: string;
  dialog?: string;
  title?: string;
  figure?: string;
  image?: string;
  caption?: string;
  position?: string;
  controls?: string;
  button?: string;
}

export interface GalleryProps {
  items: readonly GalleryItem[];
  /** 작은 사진의 `sizes`. 예: `(min-width: 768px) 33vw, 50vw` */
  thumbnailSizes?: string;
  /** 이미지 슬롯. 기본 `gallery` */
  slot?: string;
  /** 확대 보기 대화상자의 제목. 기본 "사진 크게 보기" */
  dialogTitle?: string;
  /** 닫기·이전·다음 버튼 안에 보일 것. 기본은 글자 */
  closeContent?: ReactNode;
  previousContent?: ReactNode;
  nextContent?: ReactNode;
  classNames?: GalleryClassNames;
}

/**
 * 갤러리: 작은 사진 목록과 확대 보기.
 *
 * - 작은 사진은 실제 버튼이다. 이름은 "<대체 텍스트> 크게 보기"(대체 텍스트가 없으면 "사진 3 크게 보기").
 * - 확대 보기는 모달 대화상자다. 열리면 초점이 안으로, Esc나 닫기로 닫으면 누른 작은 사진으로 돌아간다 (KWCAG 6.1.2).
 * - 이전·다음은 버튼, 좌·우 화살표, 스와이프 모두 된다. 스와이프만으로 되는 일은 없다 (6.5.1).
 * - 사진이 바뀌면 순서("3 / 12")를 `aria-live`로 알린다. 초점은 누른 버튼에 남는다.
 */
export function Gallery({
  items,
  thumbnailSizes,
  slot = 'gallery',
  dialogTitle,
  closeContent,
  previousContent,
  nextContent,
  classNames = {},
}: GalleryProps) {
  const t = useKaslT();
  const [openIndex, setOpenIndex] = useState<number | null>(null);
  const swipeStart = useRef<number | null>(null);
  const closeRef = useRef<HTMLButtonElement>(null);
  const count = items.length;
  const current = openIndex === null ? undefined : items[openIndex];

  const move = (step: 1 | -1) => {
    setOpenIndex((index) => (index === null ? null : (index + step + count) % count));
  };
  const close = () => {
    setOpenIndex(null);
  };

  const onKeyDown = (event: KeyboardEvent) => {
    if (event.key === 'ArrowRight') move(1);
    else if (event.key === 'ArrowLeft') move(-1);
  };

  const swipe = {
    onPointerDown: (event: PointerEvent) => {
      // 손가락·펜만 스와이프로 본다. 마우스로 끌면 글을 고르는 것이다(마우스는 이전·다음 버튼)
      swipeStart.current = event.pointerType === 'mouse' ? null : event.clientX;
    },
    onPointerUp: (event: PointerEvent) => {
      const start = swipeStart.current;
      swipeStart.current = null;
      if (start === null) return;
      if (event.clientX - start <= -SWIPE_DISTANCE) move(1);
      else if (event.clientX - start >= SWIPE_DISTANCE) move(-1);
    },
  };

  const nameOf = (item: GalleryItem, index: number) =>
    item.image.alt === '' ? t('kasl.gallery.photo', { index: index + 1 }) : item.image.alt;

  return (
    <>
      <ul className={classNames.list}>
        {items.map((item, index) => (
          <li key={item.id} className={classNames.item}>
            <button
              type="button"
              aria-label={t('kasl.gallery.open', { name: nameOf(item, index) })}
              className={classNames.thumbnail}
              onClick={() => {
                setOpenIndex(index);
              }}
            >
              <Image
                file={item.image}
                slot={slot}
                cover
                // 썸네일은 버튼 안이라 펼침을 넣지 않는다. 이미지 내용 글은 크게 본 창에서 보인다
                longDescription={false}
                {...(thumbnailSizes === undefined ? {} : { sizes: thumbnailSizes })}
                className={classNames.thumbnailImage}
              />
            </button>
          </li>
        ))}
      </ul>
      <Dialog
        open={current !== undefined}
        onClose={close}
        initialFocus={closeRef}
        {...(classNames.dialog === undefined ? {} : { className: classNames.dialog })}
        {...(classNames.backdrop === undefined ? {} : { backdropClassName: classNames.backdrop })}
      >
        {current !== undefined && openIndex !== null && (
          // eslint-disable-next-line jsx-a11y/no-static-element-interactions -- 안의 버튼에서 올라온 좌·우 화살표를 받는다
          <div onKeyDown={onKeyDown}>
            <DialogTitle className={classNames.title}>
              {dialogTitle ?? t('kasl.gallery.dialogTitle')}
            </DialogTitle>
            <button
              ref={closeRef}
              type="button"
              aria-label={t('kasl.dialog.close')}
              className={classNames.button}
              onClick={close}
            >
              {closeContent ?? t('kasl.dialog.close')}
            </button>
            <figure className={classNames.figure} {...swipe}>
              <Image
                file={current.image}
                slot={slot}
                sizes="100vw"
                loading="eager"
                className={classNames.image}
              />
              {current.caption !== undefined && (
                <figcaption className={classNames.caption}>{current.caption}</figcaption>
              )}
            </figure>
            <p aria-live="polite" aria-atomic="true" className={classNames.position}>
              {t('kasl.carousel.position', { current: openIndex + 1, total: count })}
            </p>
            {count > 1 && (
              <div className={classNames.controls}>
                <button
                  type="button"
                  className={classNames.button}
                  aria-label={t('kasl.gallery.previous')}
                  onClick={() => {
                    move(-1);
                  }}
                >
                  {previousContent ?? t('kasl.gallery.previous')}
                </button>
                <button
                  type="button"
                  className={classNames.button}
                  aria-label={t('kasl.gallery.next')}
                  onClick={() => {
                    move(1);
                  }}
                >
                  {nextContent ?? t('kasl.gallery.next')}
                </button>
              </div>
            )}
          </div>
        )}
      </Dialog>
    </>
  );
}
