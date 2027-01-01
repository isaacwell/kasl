import { type Dictionary, defineMessages } from '@isaacwell/kasl/headless';

/* "도움이 됐나요" 투표의 문구. */
export const koHelpfulVote = defineMessages({
  'site.helpful-vote.title': '이 페이지가 도움이 됐나요?',
  'site.helpful-vote.notice':
    '선택한 답의 수만 셉니다. 누가 답했는지는 저장하지 않으므로, 답한 뒤에는 바꾸거나 취소할 수 없습니다.',
  'site.helpful-vote.yes': '도움이 되었습니다',
  'site.helpful-vote.no': '도움이 되지 않았습니다',
  'site.helpful-vote.done':
    '답해 주셔서 고맙습니다. 지금까지 도움이 됐다는 답이 {count}번 있었습니다.',
});

export const enHelpfulVote: Dictionary<typeof koHelpfulVote> = {
  'site.helpful-vote.title': 'Was this page helpful?',
  'site.helpful-vote.notice':
    'We only count the answers. We do not store who answered, so an answer cannot be changed or withdrawn.',
  'site.helpful-vote.yes': 'Yes, it was',
  'site.helpful-vote.no': 'No, it was not',
  'site.helpful-vote.done':
    'Thank you. Visitors have found this page helpful {count} times so far.',
};
