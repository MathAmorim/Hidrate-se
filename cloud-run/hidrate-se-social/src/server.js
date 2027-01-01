'use strict';

const express = require('express');
const admin = require('firebase-admin');
const { getFirestore } = require('firebase-admin/firestore');
const { getAuth } = require('firebase-admin/auth');
const { getMessaging } = require('firebase-admin/messaging');
const {
  DEFAULT_COOLDOWN_MS,
  DEFAULT_INACTIVITY_MS,
  isValidFriendCode,
  normalizeFriendCode,
  isValidUuid,
  formatLocalDateDdMmYyyy,
  isWithinActiveWindow,
  isInactiveForNudge,
  getCooldownRemainingMinutes,
  resolveLang,
  renderInviteHtml
} = require('./nudgeLogic');

const DATABASE_ID = process.env.FIRESTORE_DATABASE_ID || 'hidrate-se-db';
const PORT = Number(process.env.PORT) || 8080;

const firebaseApp = admin.apps.length
  ? admin.app()
  : admin.initializeApp({
      credential: admin.credential.applicationDefault()
    });

const db = getFirestore(firebaseApp, DATABASE_ID);
const auth = getAuth(firebaseApp);
const messaging = getMessaging(firebaseApp);

const app = express();
app.disable('x-powered-by');
app.use(express.json({ limit: '16kb' }));

async function verifyCaller(req) {
  const header = req.headers.authorization || '';
  if (!header.startsWith('Bearer ')) {
    const err = new Error('Missing Bearer token');
    err.status = 401;
    throw err;
  }
  const idToken = header.slice('Bearer '.length).trim();
  if (!idToken) {
    const err = new Error('Empty Bearer token');
    err.status = 401;
    throw err;
  }
  const decoded = await auth.verifyIdToken(idToken);
  const uid = decoded.uid;

  const keySnap = await db.collection('user_keys').doc(uid).get();
  if (!keySnap.exists) {
    const err = new Error('User key not initialized');
    err.status = 403;
    throw err;
  }
  const publicUuid = keySnap.get('publicUuid');
  if (!isValidUuid(publicUuid)) {
    const err = new Error('Invalid publicUuid');
    err.status = 403;
    throw err;
  }
  const ownerSnap = await db.collection('public_uuid_owners').doc(publicUuid).get();
  if (!ownerSnap.exists || ownerSnap.get('uid') !== uid) {
    const err = new Error('Ownership verification failed');
    err.status = 403;
    throw err;
  }
  return { uid, publicUuid };
}

app.get('/health', (_req, res) => {
  res.status(200).json({ status: 'ok', service: 'hidrate-se-social' });
});

app.get('/invite/:code', async (req, res) => {
  const lang = resolveLang(req.headers['accept-language']);
  const code = normalizeFriendCode(req.params.code);

  res.setHeader('Content-Type', 'text/html; charset=utf-8');
  res.setHeader('Cache-Control', 'no-store');
  res.setHeader('X-Content-Type-Options', 'nosniff');

  if (!isValidFriendCode(code)) {
    return res.status(404).send(renderInviteHtml({ code: '', displayName: '', found: false, lang }));
  }

  try {
    const codeSnap = await db.collection('friend_codes').doc(code).get();
    if (!codeSnap.exists) {
      return res.status(404).send(renderInviteHtml({ code, displayName: '', found: false, lang }));
    }
    const publicUuid = codeSnap.get('publicUuid');
    let displayName = '';
    if (isValidUuid(publicUuid)) {
      const profileSnap = await db.collection('friend_profiles').doc(publicUuid).get();
      if (profileSnap.exists) {
        displayName = String(profileSnap.get('displayName') || '').slice(0, 60);
      }
    }
    return res.status(200).send(renderInviteHtml({ code, displayName, found: true, lang }));
  } catch (err) {
    console.error('Error rendering invite:', err);
    return res.status(500).send(renderInviteHtml({ code, displayName: '', found: false, lang }));
  }
});

app.post('/api/friends/nudge-hints', async (req, res) => {
  try {
    const caller = await verifyCaller(req);
    const rawList = Array.isArray(req.body?.friendPublicUuids) ? req.body.friendPublicUuids : [];
    const requestedUuids = [...new Set(rawList.filter(isValidUuid))].slice(0, 50);

    if (requestedUuids.length === 0) {
      return res.status(200).json({ hints: {} });
    }

    const nowMs = Date.now();
    const hints = {};

    await Promise.all(
      requestedUuids.map(async (friendUuid) => {
        if (friendUuid === caller.publicUuid) return;
        const mutualSnap = await db
          .collection('friendships')
          .doc(friendUuid)
          .collection('friends')
          .doc(caller.publicUuid)
          .get();
        if (!mutualSnap.exists) return;

        const [profileSnap, settingsSnap] = await Promise.all([
          db.collection('friend_profiles').doc(friendUuid).get(),
          db.collection('nudge_settings').doc(friendUuid).get()
        ]);

        const sharingEnabled = profileSnap.exists ? profileSnap.get('sharingEnabled') !== false : false;
        const profileAllow = profileSnap.exists ? profileSnap.get('allowFriendNudges') !== false : true;
        const settingsAllow = settingsSnap.exists ? settingsSnap.get('allowFriendNudges') !== false : true;
        const allowFriendNudges = sharingEnabled && profileAllow && settingsAllow;

        if (!allowFriendNudges) {
          hints[friendUuid] = { inactiveHint: false, allowFriendNudges: false };
          return;
        }

        const inactiveHint = settingsSnap.exists
          ? isInactiveForNudge({
              nowMs,
              lastDrinkAtMs: Number(settingsSnap.get('lastDrinkAt') || 0),
              profileTodayDate: String(profileSnap.get('todayDate') || ''),
              todayGoalMet: profileSnap.get('todayGoalMet') === true,
              wakeUpMinutes: Number(settingsSnap.get('wakeUpMinutes')),
              sleepMinutes: Number(settingsSnap.get('sleepMinutes')),
              utcOffsetMinutes: Number(settingsSnap.get('utcOffsetMinutes') || 0),
              thresholdMs: DEFAULT_INACTIVITY_MS
            })
          : false;

        hints[friendUuid] = { inactiveHint, allowFriendNudges: true };
      })
    );

    return res.status(200).json({ hints });
  } catch (err) {
    const status = err.status || 401;
    return res.status(status).json({ error: status === 401 ? 'UNAUTHORIZED' : 'FORBIDDEN' });
  }
});

app.post('/api/nudge', async (req, res) => {
  try {
    const caller = await verifyCaller(req);
    const toPublicUuid = req.body?.toPublicUuid;
    const reason = req.body?.reason === 'inactive' ? 'inactive' : req.body?.reason === 'hot_weather' ? 'hot_weather' : null;

    if (!isValidUuid(toPublicUuid) || !reason) {
      return res.status(400).json({ error: 'INVALID_REQUEST' });
    }
    if (toPublicUuid === caller.publicUuid) {
      return res.status(400).json({ error: 'CANNOT_NUDGE_SELF' });
    }

    // 1. Verify mutual friendship
    const [aToB, bToA] = await Promise.all([
      db.collection('friendships').doc(caller.publicUuid).collection('friends').doc(toPublicUuid).get(),
      db.collection('friendships').doc(toPublicUuid).collection('friends').doc(caller.publicUuid).get()
    ]);
    if (!aToB.exists || !bToA.exists) {
      return res.status(403).json({ error: 'NOT_FRIENDS' });
    }

    const nowMs = Date.now();
    const [callerProfileSnap, targetProfileSnap, targetSettingsSnap, tokensSnap, cooldownSnap] = await Promise.all([
      db.collection('friend_profiles').doc(caller.publicUuid).get(),
      db.collection('friend_profiles').doc(toPublicUuid).get(),
      db.collection('nudge_settings').doc(toPublicUuid).get(),
      db.collection('fcm_tokens').doc(toPublicUuid).get(),
      db.collection('nudge_cooldowns').doc(`${caller.publicUuid}_${toPublicUuid}`).get()
    ]);

    // 2. Check opt-out & sharing
    const sharingEnabled = targetProfileSnap.exists && targetProfileSnap.get('sharingEnabled') !== false;
    const profileAllow = !targetProfileSnap.exists || targetProfileSnap.get('allowFriendNudges') !== false;
    const settingsAllow = !targetSettingsSnap.exists || targetSettingsSnap.get('allowFriendNudges') !== false;
    if (!sharingEnabled || !profileAllow || !settingsAllow) {
      return res.status(403).json({ error: 'NUDGES_DISABLED' });
    }

    // 3. Check active window & goal met
    const utcOffsetMinutes = targetSettingsSnap.exists ? Number(targetSettingsSnap.get('utcOffsetMinutes') || 0) : 0;
    const recipientToday = formatLocalDateDdMmYyyy(nowMs, utcOffsetMinutes);
    if (targetProfileSnap.get('todayDate') === recipientToday && targetProfileSnap.get('todayGoalMet') === true) {
      return res.status(409).json({ error: 'GOAL_ALREADY_MET' });
    }

    if (targetSettingsSnap.exists) {
      const wakeUpMinutes = Number(targetSettingsSnap.get('wakeUpMinutes'));
      const sleepMinutes = Number(targetSettingsSnap.get('sleepMinutes'));
      if (!isWithinActiveWindow(nowMs, wakeUpMinutes, sleepMinutes, utcOffsetMinutes)) {
        return res.status(409).json({ error: 'RECIPIENT_SLEEPING' });
      }
      if (reason === 'inactive') {
        const inactive = isInactiveForNudge({
          nowMs,
          lastDrinkAtMs: Number(targetSettingsSnap.get('lastDrinkAt') || 0),
          profileTodayDate: String(targetProfileSnap.get('todayDate') || ''),
          todayGoalMet: targetProfileSnap.get('todayGoalMet') === true,
          wakeUpMinutes,
          sleepMinutes,
          utcOffsetMinutes,
          thresholdMs: DEFAULT_INACTIVITY_MS
        });
        if (!inactive) {
          return res.status(409).json({ error: 'RECENTLY_HYDRATED' });
        }
      }
    }

    // 4. Anti-spam cooldown (3h per sender -> recipient)
    if (cooldownSnap.exists) {
      const lastSentAt = Number(cooldownSnap.get('lastSentAt') || 0);
      const retryAfterMinutes = getCooldownRemainingMinutes(nowMs, lastSentAt, DEFAULT_COOLDOWN_MS);
      if (retryAfterMinutes > 0) {
        return res.status(429).json({ error: 'COOLDOWN_ACTIVE', retryAfterMinutes });
      }
    }

    // 5. Look up FCM tokens
    const rawTokens = tokensSnap.exists && Array.isArray(tokensSnap.get('tokens'))
      ? tokensSnap.get('tokens').filter((t) => typeof t === 'string' && t.length > 10)
      : [];
    if (rawTokens.length === 0) {
      return res.status(404).json({ error: 'NO_DEVICE_TOKEN' });
    }

    const fromName = String(callerProfileSnap.get('displayName') || 'Hidrate-se').slice(0, 60);

    // 6. Send data-only FCM push so Android localizes text in recipient's language + quick actions
    const multicastResult = await messaging.sendEachForMulticast({
      tokens: rawTokens,
      data: {
        type: 'friend_nudge',
        reason,
        fromName,
        sentAt: String(nowMs)
      },
      android: {
        priority: 'high',
        ttl: 3600 * 1000
      }
    });

    // Clean up invalid/unregistered tokens
    const invalidTokens = [];
    multicastResult.responses.forEach((resp, idx) => {
      if (!resp.success) {
        const code = resp.error?.code || '';
        if (
          code === 'messaging/registration-token-not-registered' ||
          code === 'messaging/invalid-registration-token'
        ) {
          invalidTokens.push(rawTokens[idx]);
        }
      }
    });
    if (invalidTokens.length > 0) {
      const remaining = rawTokens.filter((t) => !invalidTokens.includes(t));
      await db.collection('fcm_tokens').doc(toPublicUuid).set(
        { tokens: remaining, updatedAt: nowMs },
        { merge: true }
      ).catch(() => {});
    }

    if (multicastResult.successCount === 0) {
      multicastResult.responses.forEach((resp) => {
        if (!resp.success) {
          console.error('FCM send failed', resp.error?.code, resp.error?.message);
        }
      });
      if (invalidTokens.length === rawTokens.length) {
        return res.status(404).json({ error: 'NO_DEVICE_TOKEN' });
      }
      return res.status(502).json({ error: 'FCM_SEND_FAILED' });
    }

    // 7. Persist anti-spam cooldown
    await db.collection('nudge_cooldowns').doc(`${caller.publicUuid}_${toPublicUuid}`).set({
      fromPublicUuid: caller.publicUuid,
      toPublicUuid,
      reason,
      lastSentAt: nowMs
    });

    return res.status(200).json({ status: 'sent' });
  } catch (err) {
    if (err.status) {
      return res.status(err.status).json({ error: err.status === 401 ? 'UNAUTHORIZED' : 'FORBIDDEN' });
    }
    console.error('Error sending nudge:', err);
    return res.status(500).json({ error: 'INTERNAL_ERROR' });
  }
});

app.listen(PORT, '0.0.0.0', () => {
  console.log(`hidrate-se-social listening on port ${PORT}`);
});
