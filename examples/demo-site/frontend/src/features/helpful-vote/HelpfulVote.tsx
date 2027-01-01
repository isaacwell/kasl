import { useId, useState } from 'react';
import { announce, useT } from '@isaacwell/kasl/headless';
import { usePublicWrite } from '@isaacwell/kasl/site';
import { Button, FieldError } from '@isaacwell/kasl/ui';
import type { components } from '../../generated/site-api.ts';
import { i18n } from '../../i18n.ts';

type Schemas = components['schemas'];

/** 비회원 쓰기 API. 백엔드 `HelpfulVoteController.PATH`와 같은 글자다 */
const HELPFUL_VOTES_URL = '/api/public/site/helpful-votes';

export interface HelpfulVoteProps {
  /** 투표를 받는 페이지. 늘리려면 백엔드의 `HelpfulVoteController.VotedPage`에 더한다 */
  page: Schemas['HelpfulVoteRequest']['page'];
}

/**
 * 개인정보가 아닌 답을 받아 저장하는 화면의 견본. 백엔드의 `@PublicWrite`(NO_PERSONAL_DATA)와 한 쌍이다.
 * 의견을 글로 받으려면 여기에 글자 칸을 더하지 않고 공개 폼으로 만든다: 글에는 개인정보가 들어올 수 있다.
 */
export function HelpfulVote({ page }: HelpfulVoteProps) {
  const t = useT(i18n);
  const write = usePublicWrite(HELPFUL_VOTES_URL);
  const id = useId();
  const [result, setResult] = useState<string | null>(null);
  const [error, setError] = useState<unknown>(null);
  const closed = write.sending || result !== null;
  const failure = write.failureText(error);

  const vote = async (helpful: boolean) => {
    if (closed) return;
    setError(null);
    try {
      const votes = await write.send<Schemas['HelpfulVotes']>({
        page,
        helpful,
      } satisfies Schemas['HelpfulVoteRequest']);
      const done = t('site.helpful-vote.done', { count: votes.helpful });
      setResult(done);
      // 초점은 누른 버튼에 남으므로 결과를 화면 낭독기에도 알린다
      announce(done);
    } catch (reason) {
      setError(reason);
    }
  };

  return (
    <section aria-labelledby={`${id}-title`} className="flex flex-col gap-3">
      <h2 id={`${id}-title`} className="text-2xl font-bold">
        {t('site.helpful-vote.title')}
      </h2>
      <p>{t('site.helpful-vote.notice')}</p>
      {/* 답한 뒤에도 버튼을 지우지 않는다: 초점이 사라지지 않고, 왜 누를 수 없는지는 결과 글이 알린다 */}
      <div className="flex flex-wrap gap-2">
        {([true, false] as const).map((helpful) => (
          <Button
            key={String(helpful)}
            type="button"
            variant="secondary"
            aria-disabled={closed}
            aria-describedby={result === null ? undefined : `${id}-result`}
            onClick={() => void vote(helpful)}
          >
            {t(helpful ? 'site.helpful-vote.yes' : 'site.helpful-vote.no')}
          </Button>
        ))}
      </div>
      {failure !== null && <FieldError role="alert">{failure}</FieldError>}
      {result !== null && <p id={`${id}-result`}>{result}</p>}
    </section>
  );
}
