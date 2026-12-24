import { describe, expect, it } from 'vitest';
import { cameraCommand, isBlack, lookCommand, shownLook, withImage } from './phone';

describe('cameraCommand', () => {
  it.each([
    ['Ultron, open the front camera.', 'front'],
    ['switch to the rear camera', 'back'],
    ['use both cameras', 'both'],
    ['vision mode', 'on'],
    ['Open the camera please', 'on'],
    ['exit vision mode', 'off'],
    ['turn off the camera', 'off'],
  ])('%s -> %s', (said, want) => expect(cameraCommand(said, 'back')).toBe(want));

  it('flips from the camera in use', () => {
    expect(cameraCommand('flip the camera', 'back')).toBe('front');
    expect(cameraCommand('switch camera', 'front')).toBe('back');
  });

  it.each(['what is in front of the camera', 'which camera should I buy', 'close the door', 'is my vision bad'])(
    'leaves a real question alone: %s',
    (said) => expect(cameraCommand(said, 'back')).toBeNull(),
  );
});

describe('lookCommand', () => {
  it.each([
    ['Switch to humanoid.', 'humanoid'],
    ['Ultron, can you switch to your humanoid form?', 'humanoid'],
    ['change to human version please', 'humanoid'],
    ['go back to humanoid', 'humanoid'],
    ['turn on the hologram', 'humanoid'],
    ['Turn into your humanoid version now', 'humanoid'],
    ['I want you to transform into a humanoid', 'humanoid'],
    ['switch from the orb to humanoid', 'humanoid'],
    ['humanoid', 'humanoid'],
    ['switch from humanoid to orb', 'orb'],
    ['back to the orb', 'orb'],
    ['turn off the humanoid', 'orb'],
    ['exit sentinel mode', 'orb'],
  ])('%s -> %s', (said, want) => expect(lookCommand(said)).toBe(want));

  it.each(['are you a humanoid', 'what is the orb', 'search for humanoid robots', 'open the camera', 'are you human', 'close it'])(
    'leaves other requests alone: %s',
    (said) => expect(lookCommand(said)).toBeNull(),
  );
});

describe('withImage', () => {
  const msgs = [
    { role: 'system', content: 's' },
    { role: 'user', content: 'What is this?' },
  ];
  it('adds the picture to the last question only, without changing the history', () => {
    const out = withImage(msgs, 'data:image/jpeg;base64,x') as { content: unknown }[];
    expect(out[0]).toBe(msgs[0]);
    expect(out[1].content).toMatchObject([{ type: 'text' }, { type: 'image_url', image_url: { url: 'data:image/jpeg;base64,x' } }]);
    expect(msgs[1].content).toBe('What is this?');
  });
  it('sends plain text without a picture', () => expect(withImage(msgs, null)).toBe(msgs));
});

const px = (...rgb: number[]) => new Uint8ClampedArray([5, 4, 6, 255, ...rgb, 255]);

it('knows a camera that is still black from a dark scene', () => {
  expect(isBlack(px(0, 0, 0))).toBe(true);
  expect(isBlack(px(40, 22, 12))).toBe(false); // dark wood
});

it('draws the orb until the humanoid can be seen, and in the camera view', () => {
  expect(shownLook('humanoid', false, false)).toBe('orb');
  expect(shownLook('humanoid', true, false)).toBe('humanoid');
  expect(shownLook('humanoid', true, true)).toBe('orb');
  expect(shownLook('orb', true, false)).toBe('orb');
});
