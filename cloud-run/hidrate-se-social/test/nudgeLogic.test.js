'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const {
  isValidFriendCode,
  isWithinActiveWindow,
  isInactiveForNudge,
  getCooldownRemainingMinutes,
  formatLocalDateDdMmYyyy,
  renderInviteHtml
} = require('../src/nudgeLogic');

test('isValidFriendCode validates HDS-XXXX format', () => {
  assert.equal(isValidFriendCode('HDS-7K9P'), true);
  assert.equal(isValidFriendCode('hds-2a3b'), true);
  assert.equal(isValidFriendCode('HDS-01IO'), false); // ambiguous chars 0/1/I/O
  assert.equal(isValidFriendCode('INVALID'), false);
});

test('isWithinActiveWindow handles daytime and overnight windows', () => {
  // 2027-01-01 15:00 UTC -> with UTC-3 (-180) is 12:00 local (720 min)
  const noonBrt = Date.UTC(2027, 0, 1, 15, 0, 0);
  assert.equal(isWithinActiveWindow(noonBrt, 8 * 60, 22 * 60, -180), true);
  assert.equal(isWithinActiveWindow(noonBrt, 13 * 60, 22 * 60, -180), false);

  // 2027-01-01 03:30 UTC -> with UTC-3 (-180) is 00:30 local (30 min)
  const halfPastMidnightBrt = Date.UTC(2027, 0, 1, 3, 30, 0);
  // Overnight window 09:00 -> 01:00
  assert.equal(isWithinActiveWindow(halfPastMidnightBrt, 9 * 60, 1 * 60, -180), true);
  // Normal window 08:00 -> 22:00
  assert.equal(isWithinActiveWindow(halfPastMidnightBrt, 8 * 60, 22 * 60, -180), false);
});

test('isInactiveForNudge respects 3h threshold, goal met, and sleep window', () => {
  const nowMs = Date.UTC(2027, 0, 1, 17, 0, 0); // 14:00 BRT
  const today = formatLocalDateDdMmYyyy(nowMs, -180);

  // 4 hours ago -> eligible
  assert.equal(
    isInactiveForNudge({
      nowMs,
      lastDrinkAtMs: nowMs - 4 * 60 * 60 * 1000,
      profileTodayDate: today,
      todayGoalMet: false,
      wakeUpMinutes: 8 * 60,
      sleepMinutes: 22 * 60,
      utcOffsetMinutes: -180
    }),
    true
  );

  // 1 hour ago -> not eligible
  assert.equal(
    isInactiveForNudge({
      nowMs,
      lastDrinkAtMs: nowMs - 1 * 60 * 60 * 1000,
      profileTodayDate: today,
      todayGoalMet: false,
      wakeUpMinutes: 8 * 60,
      sleepMinutes: 22 * 60,
      utcOffsetMinutes: -180
    }),
    false
  );

  // Goal already met -> not eligible
  assert.equal(
    isInactiveForNudge({
      nowMs,
      lastDrinkAtMs: nowMs - 5 * 60 * 60 * 1000,
      profileTodayDate: today,
      todayGoalMet: true,
      wakeUpMinutes: 8 * 60,
      sleepMinutes: 22 * 60,
      utcOffsetMinutes: -180
    }),
    false
  );
});

test('getCooldownRemainingMinutes enforces 3h anti-spam cooldown', () => {
  const now = 1_700_000_000_000;
  assert.equal(getCooldownRemainingMinutes(now, now - 30 * 60 * 1000), 150);
  assert.equal(getCooldownRemainingMinutes(now, now - 180 * 60 * 1000), 0);
  assert.equal(getCooldownRemainingMinutes(now, 0), 0);
});

test('renderInviteHtml escapes XSS payloads and embeds deep link', () => {
  const html = renderInviteHtml({
    code: 'HDS-7K9P',
    displayName: '<script>alert(1)</script>',
    found: true,
    lang: 'pt'
  });
  assert.equal(html.includes('<script>alert(1)</script>'), false);
  assert.equal(html.includes('&lt;script&gt;alert(1)&lt;/script&gt;'), true);
  assert.equal(html.includes('hidratese://invite/HDS-7K9P'), true);
});
