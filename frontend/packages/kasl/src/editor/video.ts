import type { Node as PMNode } from '@tiptap/pm/model';
import { VIDEO_ID_RE, VIDEO_PROVIDER_RE } from './allowlist.ts';

/*
 * 동영상의 접근성 값과 그 규칙. 대화상자, 저장 전 검사(lint), 편집 화면의 표시가 함께 쓴다.
 * 서버의 `HtmlCleaner.video`와 같은 규칙이다. 다른 점은 출처 목록을 모르는 lint가 해설판의 출처를 형식으로만 보는 것뿐이다.
 */

/** 소리: 말소리가 있음, 음악·효과음만 있음, 소리 없음 */
export type VideoSound = 'speech' | 'music' | 'none';
export const VIDEO_SOUNDS: readonly VideoSound[] = ['speech', 'music', 'none'];

/**
 * 화면 해설 (WCAG 2.2 Techniques): ① 해설 필요 없음 ② 한 사람만 나와 말함(G203: 말하는 사람만 나오는 영상의 글 대체)
 * ③ 해설이 소리에 들어 있음(G226: 해설을 소리에 넣어 만든 영상, G173과 함께) ④ 화면 해설판 따로 있음(G173: 해설판을 따로 제공,
 * 말이 없는 틈이 모자라 멈추며 해설하는 버전이면 G8)
 */
export type VideoDescription = 'none-needed' | 'talking-head' | 'in-audio' | 'separate';
export const VIDEO_DESCRIPTIONS: readonly VideoDescription[] = [
  'none-needed',
  'talking-head',
  'in-audio',
  'separate',
];

/** 동영상 제목의 상한. 서버의 `HtmlCleaner.MAX_VIDEO_TITLE`과 같다 */
export const VIDEO_TITLE_MAX = 200;

/** 소리마다 고를 수 있는 화면 해설. 소리 없는 동영상은 대본이 화면 설명이라 고르지 않는다 (WCAG 1.2.1) */
export function descriptionChoices(sound: VideoSound | null): readonly VideoDescription[] {
  if (sound === 'speech') return VIDEO_DESCRIPTIONS;
  if (sound === 'music') return ['in-audio', 'separate'];
  return [];
}

/** 노드의 동영상 값 */
export interface VideoAttrs {
  provider: string;
  videoId: string;
  title: string;
  sound: VideoSound | null;
  hasCaptions: boolean;
  description: VideoDescription | null;
  describedProvider: string;
  describedVideoId: string;
  describedCaptions: boolean;
  transcript: string;
}

export function isVideoSound(value: unknown): value is VideoSound {
  return typeof value === 'string' && (VIDEO_SOUNDS as readonly string[]).includes(value);
}

export function isVideoDescription(value: unknown): value is VideoDescription {
  return typeof value === 'string' && (VIDEO_DESCRIPTIONS as readonly string[]).includes(value);
}

/** 노드의 속성을 읽는다. ProseMirror의 속성은 타입이 없어 한곳에서만 꺼낸다 */
export function videoAttrs(node: PMNode): VideoAttrs {
  const attrs = node.attrs;
  const text = (name: string) => {
    const value: unknown = attrs[name];
    return typeof value === 'string' ? value : '';
  };
  const sound: unknown = attrs['sound'];
  const description: unknown = attrs['description'];
  return {
    provider: text('provider'),
    videoId: text('videoId'),
    title: text('title'),
    sound: isVideoSound(sound) ? sound : null,
    hasCaptions: attrs['hasCaptions'] === true,
    description: isVideoDescription(description) ? description : null,
    describedProvider: text('describedProvider'),
    describedVideoId: text('describedVideoId'),
    describedCaptions: attrs['describedCaptions'] === true,
    transcript: text('transcript'),
  };
}

/** 저장을 막는 동영상의 문제(회원 글에서는 `VIDEO_ALWAYS_BLOCKED`만 막는다). 서버의 `HtmlIssue.VIDEO_*`와 하나씩 맞는다 */
export type VideoProblem =
  | 'title'
  | 'titleTooLong'
  | 'sound'
  | 'captions'
  | 'description'
  | 'describedVersion'
  | 'describedSame'
  | 'describedCaptions'
  | 'transcript';

/** 접근성 문제가 아니라 저장할 수 없는 값이라 회원 글에서도 막는 것 (서버의 `HtmlIssue.accessibility()`가 거짓) */
export const VIDEO_ALWAYS_BLOCKED: ReadonlySet<VideoProblem> = new Set([
  'titleTooLong',
  'describedVersion',
]);

/** 대본(화면 설명)이 있어야 하는지: 음악·효과음만 있거나 소리가 없거나 한 사람만 말하는 동영상(②) */
export function needsTranscript(sound: VideoSound | null, description: VideoDescription | null) {
  return (
    sound === 'music' || sound === 'none' || (sound === 'speech' && description === 'talking-head')
  );
}

/** 동영상의 문제를 화면에 놓인 차례(제목 → 소리 → 자막 → 화면 해설 → 해설판 → 대본)로 */
export function videoProblems(video: VideoAttrs): VideoProblem[] {
  const problems: VideoProblem[] = [];
  const title = cleanVideoTitle(video.title);
  if (title === '') problems.push('title');
  else if (Array.from(title).length > VIDEO_TITLE_MAX) problems.push('titleTooLong');
  if (video.sound === null) problems.push('sound');
  if (video.sound === 'speech' && !video.hasCaptions) problems.push('captions');
  const choices = descriptionChoices(video.sound);
  if (choices.length > 0) {
    if (video.description === null || !choices.includes(video.description)) {
      problems.push('description');
    } else if (video.description === 'separate') {
      if (
        !VIDEO_PROVIDER_RE.test(video.describedProvider) ||
        !VIDEO_ID_RE.test(video.describedVideoId)
      ) {
        problems.push('describedVersion');
      } else if (
        video.describedProvider === video.provider &&
        video.describedVideoId === video.videoId
      ) {
        problems.push('describedSame');
      }
      if (!video.describedCaptions) problems.push('describedCaptions');
    }
  }
  if (needsTranscript(video.sound, video.description) && video.transcript.trim() === '') {
    problems.push('transcript');
  }
  return problems;
}

/** 동영상 제목: 이어진 빈칸은 한 칸으로, 앞뒤의 빈칸은 뗀다 (서버의 `HtmlCleaner`가 제목에 하는 것) */
export function cleanVideoTitle(text: string): string {
  return text.replace(/[ \t\n\r\f]+/g, ' ').replace(/^ +| +$/g, '');
}
