import { useAiAdminT } from './messages/index.ts';
import { useLayoutEffect, useRef, useState } from 'react';
import { ConfirmDialog } from '../../admin/AdminDialog.tsx';
import { Button } from '../../admin/Button.tsx';
import { useCan } from '../../admin/auth/AuthProvider.tsx';
import type { AltTextSuggestProps } from '../../admin/extensions.tsx';
import { Notice } from '../../admin/Notice.tsx';
import { focusByCode } from '../../headless/a11y/focus.tsx';
import { announce } from '../../headless/a11y/live-region.tsx';
import { ALT_TEXT_TASK, type AiAltText, useAiAdminApi, useAiTask } from './api.ts';
import { AiGeneratedBadge, useAiCall } from './parts.tsx';

/** 서버가 받는 `context`의 길이 (`AiAltTextRequest`) */
const MAX_CONTEXT = 2000;

/**
 * 이미지 설명 칸의 AI 대체 텍스트 제안 (`POST /api/admin/ai/alt-text`).
 *
 * - AI를 쓸 수 없거나 `alt-text` 작업을 켜지 않았으면, 사이트 설정으로 이미지 전송을 켜지 않았으면(기본 꺼짐, 그때는 서버의
 *   상태에 작업이 나오지 않는다) 아무것도 그리지 않는다. 편집 화면이 글(`ImageContext`의 `target`)을 알리지 않았거나 그 글을
 *   편집할 권한이 없어도 그리지 않는다.
 * - [제안받기]를 누를 때마다 "이 이미지가 AI 공급자에게 전송됩니다"를 확인받는다. [보내기]를 눌러야 보낸다(서버도 확인 표시가
 *   없는 요청은 받지 않는다).
 * - 후보는 글자로 보이고, 사람이 [설명 입력란에 넣기]를 눌러야 칸에 들어간다. 들어간 뒤에도 사람이 확인하고 고쳐서 저장한다
 *   (대체 텍스트의 책임은 사람에게 있다, KWCAG 5.1.1). 서버는 아무것도 저장하지 않는다.
 * - AI가 확신하지 못하면(`uncertain`) "설명 요청"으로 두기를 권한다. 그 상태로 저장할 수 없는 자리(`onRequest` 없음)면 사람에게 확인하라고 한다.
 * - 이미지는 본문과 달리 보내기 전에 개인정보를 검사할 수 없다. 사진 속 얼굴과 문서가 함께 나간다는 것을 버튼 앞에 알린다.
 * - 편집 화면이 글의 정보(`ImageContext`: 보통 제목)를 알렸으면 `context`로 함께 보낸다. 이 글은 서버가 개인정보를 검사하고,
 *   전화번호·이메일이 있으면 사람이 확인해야 보낸다(작성 보조와 같은 대화상자).
 */
export function AltTextSuggest({ fileId, context, target, onUse, onRequest }: AltTextSuggestProps) {
  const t = useAiAdminT();
  const api = useAiAdminApi();
  const task = useAiTask(ALT_TEXT_TASK);
  const allowed = useCan(
    target === null ? 'never:VIEW' : `${target.menu}:${target.id === null ? 'CREATE' : 'UPDATE'}`,
  );
  /** 이미지 전송을 확인하는 중 */
  const [confirming, setConfirming] = useState(false);
  const call = useAiCall();
  const buttonRef = useRef<HTMLButtonElement>(null);
  const resultRef = useRef<HTMLParagraphElement>(null);
  const [result, setResult] = useState<AiAltText | null>(null);
  const [arrived, setArrived] = useState(0);

  useLayoutEffect(() => {
    if (arrived > 0 && resultRef.current !== null) focusByCode(resultRef.current);
  }, [arrived]);

  /** 이미지 내용을 옮긴 글: 이미지 속 글자, 이어서 도표의 설명. 저장하는 칸이 하나라 제안도 하나로 보인다 */
  const imageContent = [result?.imageText ?? '', result?.longDescription ?? '']
    .map((text) => text.trim())
    .filter((text) => text !== '')
    .join('\n\n');

  if (task === undefined || target === null || !allowed) return null;

  const suggest = async () => {
    const about = context.trim().slice(0, MAX_CONTEXT);
    const value = await call.run((confirmed) => api.altText(fileId, target, about, confirmed));
    if (value === null) return;
    setResult(value);
    setArrived((count) => count + 1);
    announce(
      t(
        !value.uncertain
          ? 'kasl.ai.alt.ready'
          : onRequest === undefined
            ? 'kasl.ai.alt.readyUncertain.check'
            : 'kasl.ai.alt.readyUncertain',
      ),
    );
  };
  const close = (message: string) => {
    setResult(null);
    announce(message);
    if (buttonRef.current !== null) focusByCode(buttonRef.current);
  };

  return (
    <>
      <div className="border-line rounded-card flex flex-col gap-2 border p-3" data-kasl-ai-alt="">
        <p className="text-text-muted">{t('kasl.ai.alt.description')}</p>
        <div>
          <Button
            ref={buttonRef}
            size="sm"
            aria-disabled={call.busy ? true : undefined}
            onClick={() => {
              if (!call.busy) setConfirming(true);
            }}
          >
            {t('kasl.ai.alt.action')}
          </Button>
        </div>
        <p role="status">{call.waiting ? t('kasl.ai.alt.running') : ''}</p>
        {call.failure !== null && <Notice tone="danger">{call.failure}</Notice>}
        {result !== null && (
          <div className="flex flex-col gap-2" data-kasl-ai-suggestion="alt-text">
            <p
              ref={resultRef}
              tabIndex={-1}
              className="flex flex-wrap items-center gap-2 font-bold"
            >
              {t('kasl.ai.alt.suggestion')}
              <AiGeneratedBadge />
            </p>
            <dl className="flex flex-col gap-2">
              <div>
                <dt className="font-bold">{t('kasl.altFields.alt')}</dt>
                <dd className="whitespace-pre-wrap">{result.alt}</dd>
              </div>
              {imageContent !== '' && (
                <div>
                  <dt className="font-bold">{t('kasl.ai.alt.imageContent')}</dt>
                  <dd className="whitespace-pre-wrap">{imageContent}</dd>
                </div>
              )}
            </dl>
            {result.uncertain && (
              <Notice tone="warning">
                {t(
                  onRequest === undefined ? 'kasl.ai.alt.uncertain.check' : 'kasl.ai.alt.uncertain',
                )}
              </Notice>
            )}
            <div className="flex flex-wrap gap-2">
              <Button
                size="sm"
                variant={result.uncertain ? 'secondary' : 'primary'}
                onClick={() => {
                  onUse({ alt: result.alt, longDescription: imageContent });
                  close(t('kasl.ai.alt.used'));
                }}
              >
                {t('kasl.ai.alt.use')}
              </Button>
              {result.uncertain && onRequest !== undefined && (
                <Button
                  size="sm"
                  variant="primary"
                  onClick={() => {
                    onRequest();
                    close(t('kasl.ai.alt.requested'));
                  }}
                >
                  {t('kasl.ai.alt.request')}
                </Button>
              )}
              <Button
                size="sm"
                onClick={() => {
                  close(t('kasl.ai.writing.discarded'));
                }}
              >
                {t('kasl.ai.writing.discard')}
              </Button>
            </div>
          </div>
        )}
      </div>
      {/* 이미지 전송 확인. 누를 때마다 묻는다 */}
      <ConfirmDialog
        open={confirming}
        title={t('kasl.ai.alt.send.title')}
        description={t('kasl.ai.alt.send.body')}
        confirmLabel={t('kasl.ai.alt.send.confirm')}
        cancelLabel={t('kasl.ai.alt.send.cancel')}
        onConfirm={() => {
          setConfirming(false);
          void suggest();
        }}
        onCancel={() => {
          setConfirming(false);
          announce(t('kasl.ai.alt.send.cancelled'));
          if (buttonRef.current !== null) focusByCode(buttonRef.current);
        }}
      />
      {/* 개인정보 확인 대화상자. 제안 상자 밖에 둔다(상자 안의 버튼은 [제안받기]와 제안의 버튼뿐이다) */}
      {call.dialog}
    </>
  );
}
