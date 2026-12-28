import { useAiAdminT } from './messages/index.ts';
import { useId, useLayoutEffect, useRef, useState } from 'react';
import { TextAreaField } from '../../admin/AdminForm.tsx';
import { Button } from '../../admin/Button.tsx';
import { useCan } from '../../admin/auth/AuthProvider.tsx';
import type { WritingAssistProps } from '../../admin/extensions.tsx';
import { Notice } from '../../admin/Notice.tsx';
import { focusByCode } from '../../headless/a11y/focus.tsx';
import { announce } from '../../headless/a11y/live-region.tsx';
import {
  type AiTaskResult,
  type AiTaskView,
  WRITING_TASKS,
  type WritingTaskKey,
  useAiAdminApi,
  useAiStatus,
} from './api.ts';
import { AiGeneratedBadge, PersonalDataNote, useAiCall } from './parts.tsx';

const ISSUE_TYPES = {
  'personal-data': 'kasl.ai.writing.issue.personalData',
  'vague-link': 'kasl.ai.writing.issue.vagueLink',
  other: 'kasl.ai.writing.issue.other',
} as const;

interface Issue {
  type: string;
  excerpt: string;
  suggestion: string;
}

const textOf = (value: unknown) => (typeof value === 'string' ? value : '');

/** 내용 점검 결과의 항목을 모양을 확인해 읽는다(서버의 값이라도 그대로 믿지 않는다) */
function issuesOf(data: Record<string, unknown> | null): Issue[] {
  const raw = data?.['issues'];
  if (!Array.isArray(raw)) return [];
  return raw.flatMap((entry: unknown) => {
    if (typeof entry !== 'object' || entry === null) return [];
    const item = entry as Record<string, unknown>;
    return [
      {
        type: textOf(item['type']),
        excerpt: textOf(item['excerpt']),
        suggestion: textOf(item['suggestion']),
      },
    ];
  });
}

/** 꾸밈 없는 글을 본문에 넣을 문단으로 만든다(글자는 글자로만 들어간다) */
function paragraph(text: string): string {
  const node = document.createElement('p');
  node.textContent = text;
  return node.outerHTML;
}

/** 저장본 HTML을 미리 보일 때 이미지는 뺀다: 저장본의 이미지는 주소가 없다. 적용하면 그대로 들어간다 */
const withoutImages = (html: string) => html.replace(/<img\b[^>]*>/gi, '');
const hasImages = (html: string) => /<img\b/i.test(html);

/**
 * 글 편집 화면의 AI 작성 보조: 요약, 검색 설명, 다듬기, 초안, 내용 점검.
 *
 * - AI를 쓸 수 없으면(모듈 없음, 꺼짐, 일시 중지) **아무것도 그리지 않는다.** 켠 작업의 버튼만 보인다.
 * - 그 글을 편집할 권한이 있는 사람만 부를 수 있다: 요청에 이 화면의 글(`target`)을 싣고 서버가 그 메뉴의 만들기·고치기 권한을 본다.
 *   권한이 없으면(만들기·고치기 권한 둘 다 없음) 구역을 그리지 않는다.
 * - 결과는 **제안**이다. "AI가 만든 내용"이라고 표시하고, 사람이 [적용]을 눌러야 글에 들어간다. 적용해도 저장 전에는
 *   서버의 글이 바뀌지 않는다. 적용하면 `onApplied`를 불러 편집 화면이 저장 요청에 `aiAssist: "WRITING"`을 싣게 한다.
 * - `HTML` 결과(다듬기, 초안)만 HTML로 보이고 넣는다. 그 밖의 결과는 글자로만 보인다.
 * - 새 제안이 오면 한 번 알리고 초점을 제안의 제목으로 옮긴다. 적용하거나 버리면 초점이 구역의 제목으로 돌아간다.
 */
export function WritingAssist({ target, body, title, onApplied }: WritingAssistProps) {
  const t = useAiAdminT();
  const allowed = useCan(`${target.menu}:${target.id === null ? 'CREATE' : 'UPDATE'}`);
  const api = useAiAdminApi();
  const status = useAiStatus();
  const call = useAiCall();
  const headingId = useId();
  const headingRef = useRef<HTMLHeadingElement>(null);
  const resultRef = useRef<HTMLHeadingElement>(null);
  const outlineRef = useRef<HTMLTextAreaElement>(null);
  const [instruction, setInstruction] = useState('');
  const [outline, setOutline] = useState('');
  const [outlineError, setOutlineError] = useState<string>();
  const [running, setRunning] = useState<string | null>(null);
  const [result, setResult] = useState<{ task: AiTaskView; value: AiTaskResult } | null>(null);
  /** 결과가 새로 올 때마다 올린다. 그려진 뒤에 초점을 옮긴다 */
  const [arrived, setArrived] = useState(0);

  useLayoutEffect(() => {
    if (arrived > 0 && resultRef.current !== null) focusByCode(resultRef.current);
  }, [arrived]);

  if (status?.available !== true || !allowed) return null;
  const tasks = WRITING_TASKS.flatMap((key) => {
    const task = status.tasks.find((candidate) => candidate.key === key && candidate.runnable);
    return task === undefined ? [] : [task];
  });
  if (tasks.length === 0) return null;
  const offers = (key: WritingTaskKey) => tasks.some((task) => task.key === key);

  const start = async (task: AiTaskView) => {
    const key = task.key as WritingTaskKey;
    call.clear();
    setOutlineError(undefined);
    const input: Record<string, string> = {};
    if (key === 'draft') {
      if (outline.trim() === '') {
        const message = t('kasl.ai.writing.error.outline');
        setOutlineError(message);
        announce(message, 'assertive');
        if (outlineRef.current !== null) focusByCode(outlineRef.current);
        return;
      }
      input['outline'] = outline.trim();
    } else {
      const snapshot = body.current?.snapshot() ?? null;
      if (snapshot === null) {
        call.fail(t('kasl.ai.writing.error.notReady'));
        return;
      }
      if (snapshot.html === '') {
        call.fail(t('kasl.ai.writing.error.emptyBody'));
        return;
      }
      input['text'] = snapshot.html;
    }
    if ((key === 'polish' || key === 'draft') && instruction.trim() !== '') {
      input['instruction'] = instruction.trim();
    }
    if (Object.values(input).some((value) => value.length > task.maxInputChars)) {
      call.fail(t('kasl.ai.writing.error.tooLong', { max: task.maxInputChars }));
      return;
    }
    setRunning(task.label);
    const value = await call.run((confirmed) => api.runTask(task.key, input, confirmed, target));
    setRunning(null);
    if (value === null) return;
    setResult({ task, value });
    setArrived((count) => count + 1);
    announce(t('kasl.ai.writing.ready', { task: task.label }));
  };

  const close = (message: string) => {
    setResult(null);
    announce(message);
    if (headingRef.current !== null) focusByCode(headingRef.current);
  };
  /** 본문을 바꾼다. 이미지 설명은 지금 본문의 것을 그대로 둔다(제안은 글자만 바꾼다) */
  const applyBody = (html: (current: string) => string) => {
    const handle = body.current;
    const snapshot = handle?.snapshot() ?? null;
    if (handle === null || snapshot === null) {
      call.fail(t('kasl.ai.writing.error.notReady'));
      return;
    }
    handle.replace({ html: html(snapshot.html), images: snapshot.images });
    onApplied();
    close(t('kasl.ai.writing.applied.body'));
  };

  const key = result?.task.key;
  const data = result?.value.data ?? null;
  const text = result?.value.text ?? '';
  const issues = key === 'content-check' ? issuesOf(data) : [];
  const seoTitle = key === 'seo-meta' ? textOf(data?.['title']) : '';

  return (
    <section
      aria-labelledby={headingId}
      className="border-line rounded-card flex flex-col gap-4 border p-4"
      data-kasl-ai-writing=""
    >
      <h2 id={headingId} ref={headingRef} tabIndex={-1} className="text-xl font-bold">
        {t('kasl.ai.writing.title')}
      </h2>
      <p className="text-text-muted">
        {t('kasl.ai.writing.description', {
          replace: t('kasl.ai.writing.apply.replace'),
          prepend: t('kasl.ai.writing.apply.prepend'),
          title: t('kasl.ai.writing.apply.title'),
        })}{' '}
        {t('kasl.ai.limit.today', {
          used: status.limit.usedToday,
          limit: status.limit.dailyLimit,
        })}
      </p>
      {offers('draft') && (
        <TextAreaField
          label={t('kasl.ai.writing.outline')}
          help={t('kasl.ai.writing.outline.help')}
          autoComplete="off"
          rows={3}
          value={outline}
          error={outlineError}
          inputRef={outlineRef}
          onChange={(value) => {
            setOutline(value);
            setOutlineError(undefined);
          }}
        />
      )}
      {(offers('polish') || offers('draft')) && (
        <TextAreaField
          label={t('kasl.ai.writing.instruction')}
          optional
          help={t('kasl.ai.writing.instruction.help')}
          autoComplete="off"
          rows={2}
          value={instruction}
          onChange={setInstruction}
        />
      )}
      <div className="flex flex-wrap gap-2">
        {tasks.map((task) => (
          <Button
            key={task.key}
            aria-disabled={call.busy ? true : undefined}
            onClick={() => {
              if (!call.busy) void start(task);
            }}
          >
            {task.label}
          </Button>
        ))}
      </div>
      <p role="status">
        {running === null || !call.waiting ? '' : t('kasl.ai.writing.running', { task: running })}
      </p>
      {call.failure !== null && <Notice tone="danger">{call.failure}</Notice>}

      {result !== null && (
        <div
          className="border-line-strong rounded-card flex flex-col gap-3 border p-4"
          data-kasl-ai-suggestion={result.task.key}
        >
          <div className="flex flex-wrap items-center gap-2">
            <h3 ref={resultRef} tabIndex={-1} className="text-lg font-bold">
              {t('kasl.ai.writing.suggestion', { task: result.task.label })}
            </h3>
            <AiGeneratedBadge />
          </div>
          <p className="text-text-muted">{t('kasl.ai.writing.suggestion.help')}</p>

          {result.task.output === 'HTML' && (
            <>
              {/* nosemgrep: kasl-react-dangerous-html -- 서버가 HtmlSanitizer로 정화한 AI 결과만 넣는다(AiTask) */}
              <div
                data-kasl-body=""
                className="border-line rounded-card border p-3"
                // 서버가 정화해 낸 HTML 결과만 HTML로 넣는다(`output: HTML`). 그 밖의 결과는 아래에서 글자로 넣는다
                dangerouslySetInnerHTML={{ __html: withoutImages(text) }}
              />
              {hasImages(text) && <p>{t('kasl.ai.writing.imagesKept')}</p>}
            </>
          )}
          {result.task.output === 'TEXT' && (
            <p className="border-line rounded-card border p-3 whitespace-pre-wrap">{text}</p>
          )}
          {key === 'seo-meta' && (
            <dl className="border-line rounded-card flex flex-col gap-2 border p-3">
              <div>
                <dt className="font-bold">{t('kasl.ai.writing.seo.title')}</dt>
                <dd className="whitespace-pre-wrap">{seoTitle}</dd>
              </div>
              <div>
                <dt className="font-bold">{t('kasl.ai.writing.seo.description')}</dt>
                <dd className="whitespace-pre-wrap">{textOf(data?.['description'])}</dd>
              </div>
            </dl>
          )}
          {key === 'content-check' &&
            (issues.length === 0 ? (
              <p>{t('kasl.ai.writing.issues.none')}</p>
            ) : (
              <ul className="flex list-disc flex-col gap-2 ps-6">
                {issues.map((issue, index) => (
                  <li key={`${index}:${issue.excerpt}`}>
                    <strong>
                      {t(
                        issue.type in ISSUE_TYPES
                          ? ISSUE_TYPES[issue.type as keyof typeof ISSUE_TYPES]
                          : ISSUE_TYPES.other,
                      )}
                    </strong>
                    {issue.excerpt !== '' && (
                      <q className="ms-2 whitespace-pre-wrap">{issue.excerpt}</q>
                    )}
                    {issue.suggestion !== '' && (
                      <p className="whitespace-pre-wrap">{issue.suggestion}</p>
                    )}
                  </li>
                ))}
              </ul>
            ))}
          <PersonalDataNote
            masked={result.value.maskedPersonalData}
            confirmed={result.value.confirmedPersonalData}
          />

          <div className="flex flex-wrap gap-2">
            {result.task.output === 'HTML' && (
              <Button
                variant="primary"
                onClick={() => {
                  applyBody(() => text);
                }}
              >
                {t('kasl.ai.writing.apply.replace')}
              </Button>
            )}
            {key === 'summarize' && (
              <Button
                variant="primary"
                onClick={() => {
                  applyBody((current) => `${paragraph(text)}${current}`);
                }}
              >
                {t('kasl.ai.writing.apply.prepend')}
              </Button>
            )}
            {key === 'seo-meta' && title !== undefined && seoTitle !== '' && (
              <Button
                variant="primary"
                onClick={() => {
                  title.apply(seoTitle);
                  onApplied();
                  close(t('kasl.ai.writing.applied.title'));
                }}
              >
                {t('kasl.ai.writing.apply.title')}
              </Button>
            )}
            <Button
              onClick={() => {
                close(t('kasl.ai.writing.discarded'));
              }}
            >
              {t('kasl.ai.writing.discard')}
            </Button>
          </div>
        </div>
      )}
      {call.dialog}
    </section>
  );
}
