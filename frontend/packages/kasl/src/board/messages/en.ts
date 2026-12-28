import type { Dictionary } from '../../i18n/dictionary.ts';
import type { koBoard } from './ko.ts';

export const enBoard: Dictionary<typeof koBoard> = {
  'kasl.board.public.summary': '{count} posts in total, page {page}.',
  'kasl.board.public.searchSummary': '{count} results for "{q}", page {page}.',
  'kasl.board.public.categories': 'Categories',
  'kasl.board.public.allCategories': 'All',
  'kasl.board.public.search': 'Search {board}',
  'kasl.board.public.searchLabel': 'Search titles and text',
  'kasl.board.public.searchSubmit': 'Search',
  'kasl.board.public.total': '{count} in total',
  'kasl.board.public.searchTotal': '{count} results for "{q}"',
  'kasl.board.public.empty': 'There are no posts yet.',
  'kasl.board.public.emptySearch': 'No posts match. Try another word.',
  'kasl.board.public.noSuchPage': 'There is no such page.',
  'kasl.board.public.firstPage': 'Go to the first page',
  'kasl.board.public.pinned': '[Notice]',
  'kasl.board.public.unpublished': 'This post has not been published yet.',
  'kasl.board.public.attachments': 'Attachments',
  'kasl.board.public.backToList': 'Back to {board}',
};
