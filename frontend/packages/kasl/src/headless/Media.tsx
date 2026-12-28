import {
  type AudioHTMLAttributes,
  type ReactNode,
  type VideoHTMLAttributes,
  useRef,
  useState,
} from 'react';
import { useKaslT } from '../i18n/react.tsx';
import { usePrefersReducedMotion } from './a11y/motion.ts';

/** 자막 파일 하나 (WebVTT) */
export interface CaptionTrack {
  src: string;
  /** 자막의 언어 (BCP 47) */
  srcLang: string;
  /** 자막 메뉴에 보이는 이름 */
  label: string;
}

export interface VideoProps extends Omit<VideoHTMLAttributes<HTMLVideoElement>, 'muted' | 'title'> {
  /** 동영상의 이름. 화면 낭독기가 읽는다 */
  title: string;
  /** 자막. 자막이 없으면 `transcript`가 있어야 한다 (KWCAG 5.2.1) */
  captions?: readonly CaptionTrack[];
  /** 대본. 동영상 **바로 아래**에 그린다. 소리 없는 동영상은 내용 설명을 넣는다 */
  transcript?: ReactNode;
  /** 자동 재생이 아닐 때만 뜻이 있다. 자동 재생이면 항상 소리가 꺼진다 */
  muted?: boolean;
  /** 정지·재생 버튼(자동 재생하면서 기본 조작 막대가 없을 때 그린다)의 클래스 */
  toggleClassName?: string;
  transcriptClassName?: string;
}

/**
 * 동영상 감싸개.
 *
 * - 자동 재생이면 **항상 무음**이다. 소리가 3초 넘게 저절로 나지 않게 한다 (KWCAG 5.4.2).
 * - "움직임 줄이기" 설정이면 자동 재생하지 않는다.
 * - 자동 재생하면서 조작 막대를 숨긴 동영상(배경 동영상)에는 정지·재생 버튼을 그린다.
 *   자동으로 움직이는 콘텐츠는 예외 없이 멈출 수 있어야 한다 (6.2.2).
 * - 자막(`<track>`) 또는 대본을 받는다. 대본은 동영상 바로 아래에 나온다 (5.2.1).
 */
export function Video({
  title,
  captions = [],
  transcript,
  autoPlay = false,
  muted = false,
  controls,
  toggleClassName,
  transcriptClassName,
  children,
  ...rest
}: VideoProps) {
  const t = useKaslT();
  const reducedMotion = usePrefersReducedMotion();
  const videoRef = useRef<HTMLVideoElement>(null);
  const autoPlays = autoPlay && !reducedMotion;
  const showControls = controls ?? !autoPlay;
  const [paused, setPaused] = useState(!autoPlays);

  const toggle = () => {
    const video = videoRef.current;
    if (video === null) return;
    if (video.paused) void video.play();
    else video.pause();
  };

  return (
    <>
      {/* 자막은 captions(<track>)로, 자막이 없는 동영상은 transcript(대본)로 준다 */}
      {/* eslint-disable-next-line jsx-a11y/media-has-caption */}
      <video
        ref={videoRef}
        aria-label={title}
        playsInline
        {...rest}
        autoPlay={autoPlays}
        muted={autoPlay || muted}
        controls={showControls}
        onPlay={(event) => {
          setPaused(false);
          rest.onPlay?.(event);
        }}
        onPause={(event) => {
          setPaused(true);
          rest.onPause?.(event);
        }}
      >
        {children}
        {captions.map((track, index) => (
          <track
            key={track.src}
            kind="captions"
            src={track.src}
            srcLang={track.srcLang}
            label={track.label}
            default={index === 0}
          />
        ))}
      </video>
      {autoPlay && !showControls && (
        <button type="button" className={toggleClassName} onClick={toggle}>
          {paused ? t('kasl.media.play') : t('kasl.media.pause')}
        </button>
      )}
      {transcript !== undefined && (
        <div className={transcriptClassName} data-kasl-transcript="">
          {transcript}
        </div>
      )}
    </>
  );
}

export interface AudioProps extends Omit<AudioHTMLAttributes<HTMLAudioElement>, 'muted' | 'title'> {
  /** 오디오의 이름 */
  title: string;
  /** 대본. 오디오 바로 아래에 그린다 */
  transcript?: ReactNode;
  muted?: boolean;
  transcriptClassName?: string;
}

/**
 * 오디오 감싸개. 자동 재생이면 항상 무음으로 시작하고(KWCAG 5.4.2), 조작 막대를 항상 보인다.
 * 대본은 오디오 바로 아래에 나온다.
 */
export function Audio({
  title,
  transcript,
  autoPlay = false,
  muted = false,
  transcriptClassName,
  children,
  ...rest
}: AudioProps) {
  return (
    <>
      {/* 오디오의 자막은 대본으로 준다 */}
      {/* eslint-disable-next-line jsx-a11y/media-has-caption */}
      <audio aria-label={title} {...rest} autoPlay={autoPlay} muted={autoPlay || muted} controls>
        {children}
      </audio>
      {transcript !== undefined && (
        <div className={transcriptClassName} data-kasl-transcript="">
          {transcript}
        </div>
      )}
    </>
  );
}
