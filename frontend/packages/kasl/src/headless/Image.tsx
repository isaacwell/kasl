import type { CSSProperties, ImgHTMLAttributes } from 'react';

/** 보관본에서 만든 사본 하나 */
export interface PublicImageVariant {
  /** 사본의 폭(px) */
  width: number;
  /** media 도메인까지 채운 주소 */
  url: string;
}

/**
 * 반응형 이미지 한 장의 값. KASL 공개 API가 이미지를 내보내는 모양이기도 하다:
 * 백엔드의 `files.publicImages(owner, role)`가 만드는 값과 같다. 다른 서버의 이미지도 이 모양으로 바꿔 쓸 수 있다.
 */
export interface PublicImage {
  /** 보관본의 주소 */
  url: string;
  /** 보관본의 가로(px) */
  width: number;
  /** 보관본의 세로(px) */
  height: number;
  /** 사본 목록. 보관본은 들어 있지 않다 */
  variants: readonly PublicImageVariant[];
  /** 대체 텍스트. 장식용 이미지는 빈 문자열 */
  alt: string;
  /** 이미지 내용을 옮긴 글(글자나 도표가 있는 이미지). 없으면 null */
  longDescription: string | null;
  /** 잘라 보여 줄 때의 기준점. 가로·세로 각각 0(왼쪽·위)~1(오른쪽·아래). 없으면 가운데 */
  focalPoint: { x: number; y: number } | null;
}

/** 이미지를 놓는 자리의 배치. KASL 사이트에서는 사이트 설정의 이미지 슬롯이 이 값이다 */
export interface ImageLayout {
  /** 화면에 보이는 최대 폭(px) */
  displayWidth: number;
  /** 고정 비율(`16:9`). 비율 규칙이 없으면 null */
  aspect: string | null;
}

/**
 * `srcset`을 만든다. 사본과 보관본을 **모두** 후보로 넣는다.
 * 사본이 480 하나뿐인 슬롯(`portrait`, `logo`)도 고해상도 화면에서 보관본이 쓰이게 하려는 것이다.
 * 같은 폭이 겹치면 사본을 쓴다.
 */
export function buildSrcSet(file: PublicImage): string {
  return imageCandidates(file)
    .map((candidate) => `${candidate.url} ${candidate.width}w`)
    .join(', ');
}

/** 폭 오름차순의 후보(사본 + 보관본) */
export function imageCandidates(file: PublicImage): PublicImageVariant[] {
  const byWidth = new Map<number, string>([[file.width, file.url]]);
  for (const variant of file.variants) byWidth.set(variant.width, variant.url);
  return [...byWidth].map(([width, url]) => ({ width, url })).sort((a, b) => a.width - b.width);
}

/** 자리의 최대 표시 폭으로 만든 기본 `sizes`: 그 폭보다 넓은 화면에서는 그 폭, 좁으면 화면 폭 */
export function defaultSizes(layout: ImageLayout | undefined): string {
  return layout === undefined
    ? '100vw'
    : `(min-width: ${layout.displayWidth}px) ${layout.displayWidth}px, 100vw`;
}

/** 기준점을 `object-position` 값으로 */
export function focalPosition(file: PublicImage): string {
  const { x, y } = file.focalPoint ?? { x: 0.5, y: 0.5 };
  const percent = (value: number) => `${Math.round(Math.min(Math.max(value, 0), 1) * 1000) / 10}%`;
  return `${percent(x)} ${percent(y)}`;
}

export interface ResponsiveImageProps extends Omit<
  ImgHTMLAttributes<HTMLImageElement>,
  'src' | 'srcSet' | 'width' | 'height' | 'alt'
> {
  file: PublicImage;
  /** 놓는 자리의 배치. 기본 `sizes`와 비율을 정한다. 없으면 화면 폭, 비율 없음 */
  layout?: ImageLayout | undefined;
  /** 화면 배치에 맞춘 `sizes`. 없으면 자리의 최대 표시 폭으로 만든다 */
  sizes?: string | undefined;
  /**
   * 상자를 채우도록 잘라 보여 줄지(`object-fit: cover` + 기준점). 기본은 자리에 고정 비율이 있을 때만 true.
   * 목록 카드처럼 비율이 다른 자리에 같은 이미지를 쓸 때 true로 준다.
   */
  cover?: boolean | undefined;
}

/**
 * 반응형 이미지. 서버나 사이트 설정에 기대지 않는다.
 * KASL 사이트는 슬롯 이름으로 배치를 고르는 `@isaacwell/kasl/site`의 `Image`를 쓴다.
 *
 * - `srcset`: 사본과 보관본 모두. `src`는 `srcset`을 모르는 환경용으로 표시 폭에 가장 가까운 후보.
 * - `width`·`height`: 보관본 값. 불러오기 전에 자리를 잡아 화면이 밀리지 않게 한다.
 * - `alt`: 받은 대체 텍스트 그대로. 장식용은 빈 값이다. 여기서 바꾸지 않는다 (KWCAG 5.1.1).
 * - 잘라 보여 줄 때 기준점을 `object-position`으로 쓴다.
 */
export function ResponsiveImage({
  file,
  layout,
  sizes,
  cover,
  style,
  ...rest
}: ResponsiveImageProps) {
  const candidates = imageCandidates(file);
  const fallback =
    candidates.find((candidate) => candidate.width >= (layout?.displayWidth ?? 0)) ??
    candidates.at(-1);

  const aspect = layout?.aspect ?? null;
  const fill = cover ?? aspect !== null;
  const imageStyle: CSSProperties = {
    ...(aspect === null ? {} : { aspectRatio: aspect.replace(':', ' / ') }),
    ...(fill ? { objectFit: 'cover', objectPosition: focalPosition(file) } : {}),
    ...style,
  };

  return (
    <img
      loading="lazy"
      decoding="async"
      {...rest}
      src={fallback?.url ?? file.url}
      srcSet={buildSrcSet(file)}
      sizes={sizes ?? defaultSizes(layout)}
      width={file.width}
      height={file.height}
      alt={file.alt}
      style={imageStyle}
    />
  );
}
