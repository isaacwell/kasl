import { createContext, useContext } from 'react';
import { type ImageSlotConfig, defaultImageSlots } from '../config/site-config.ts';
import { ResponsiveImage, type ResponsiveImageProps } from '../headless/Image.tsx';
import { useKaslT } from '../i18n/react.tsx';
import { TextAlternative } from './TextAlternative.tsx';

const ImageSlotsContext =
  createContext<Readonly<Record<string, ImageSlotConfig>>>(defaultImageSlots);

/** 사이트 설정의 이미지 슬롯을 아래 `<Image>`에 알려 준다. 공개 앱(`createPublicApp`)이 감싼다. */
export const ImageSlotsProvider = ImageSlotsContext.Provider;

export interface ImageProps extends Omit<ResponsiveImageProps, 'layout'> {
  /** 이미지 슬롯 이름(사이트 설정 `imageSlots`). 기본 `sizes`와 비율을 정한다 */
  slot?: string;
  /**
   * 이미지 내용을 옮긴 글(`file.longDescription`)을 이미지 바로 뒤의 "이미지 내용 글로 보기" 펼침으로 보일지. 기본 true.
   * 펼침은 버튼이므로 이미지가 링크·버튼 안에 있으면 false로 끄고, 펼침은 그 링크·버튼 밖에 따로 둔다
   * (`TextAlternative`, 팝업존·갤러리 썸네일이 그렇게 한다)
   */
  longDescription?: boolean;
}

/**
 * KASL 사이트의 이미지 (`docs/design-guide-site.md` "4. 이미지"): 슬롯 이름으로 사이트 설정의 배치를 골라
 * `@isaacwell/kasl/headless`의 `ResponsiveImage`로 그린다. `file`은 공개 API가 준 값(`PublicImage`)이다.
 * 이미지 내용을 옮긴 글이 있으면 이미지 뒤에 펼침으로 보인다(WCAG 1.1.1·1.4.5).
 */
export function Image({ slot, longDescription = true, ...rest }: ImageProps) {
  const slots = useContext(ImageSlotsContext);
  const t = useKaslT();
  const image = <ResponsiveImage {...rest} layout={slot === undefined ? undefined : slots[slot]} />;
  const text = rest.file.longDescription ?? '';
  if (!longDescription || text.trim() === '') return image;
  return (
    <>
      {image}
      <TextAlternative summary={t('kasl.image.longDescription')} text={text} />
    </>
  );
}
