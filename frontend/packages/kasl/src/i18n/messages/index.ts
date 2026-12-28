import { createI18n } from '../dictionary.ts';
import { en } from './en.ts';
import { ko } from './ko.ts';

/** 코어 화면 문구. 코어가 제공하는 언어는 한국어와 영어이고, 그 밖의 언어는 한국어로 보인다. */
export const kaslI18n = createI18n('ko', ko, { en });

export type KaslMessageKey = keyof typeof ko;
