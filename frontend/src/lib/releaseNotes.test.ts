import { beforeEach, expect, it, vi } from 'vitest';
import { version } from '../../../android/src-tauri/tauri.conf.json';
import { NOTES, notesSeen, unseenNotes } from './releaseNotes';

const store = new Map<string, string>();
beforeEach(() => {
  store.clear();
  vi.stubGlobal('localStorage', { getItem: (k: string) => store.get(k) ?? null, setItem: (k: string, v: string) => store.set(k, v) });
});

it('has notes for the version being built, newest first', () => {
  expect(NOTES[0].version).toBe(version);
});

it('shows what is new once after an update', () => {
  store.set('ultron.setup', '1');
  expect(unseenNotes('1.0.5-test')?.version).toBe('1.0.5');
  expect(unseenNotes('1.0.5')?.version).toBe('1.0.5'); // not closed yet
  notesSeen('1.0.5-test');
  expect(unseenNotes('1.0.5')).toBeNull();
  expect(unseenNotes('1.0.4')?.version).toBe('1.0.4');
});

it('stays quiet on a first install, without a version, or without notes', () => {
  expect(unseenNotes('')).toBeNull();
  expect(unseenNotes('1.0.5')).toBeNull();
  store.set('ultron.settings', '{}');
  expect(unseenNotes('1.0.5')).toBeNull(); // the first install counts as seen
  expect(unseenNotes('9.9.9')).toBeNull();
});
