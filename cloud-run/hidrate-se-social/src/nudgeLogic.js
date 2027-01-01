'use strict';

const FRIEND_CODE_REGEX = /^HDS-[A-Z2-9]{4}$/;
const UUID_REGEX = /^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$/;

const DEFAULT_INACTIVITY_MS = 3 * 60 * 60 * 1000; // 3 hours
const DEFAULT_COOLDOWN_MS = 3 * 60 * 60 * 1000;   // 3 hours

function isValidFriendCode(code) {
  return typeof code === 'string' && FRIEND_CODE_REGEX.test(code.trim().toUpperCase());
}

function normalizeFriendCode(code) {
  if (typeof code !== 'string') return '';
  return code.trim().toUpperCase();
}

function isValidUuid(value) {
  return typeof value === 'string' && UUID_REGEX.test(value);
}

/**
 * Formats a timestamp in the recipient's local timezone offset as DD/MM/YYYY
 * matching the Android app's DateUtils format.
 */
function formatLocalDateDdMmYyyy(nowMs, utcOffsetMinutes = 0) {
  const safeOffset = Number.isFinite(utcOffsetMinutes)
    ? Math.max(-720, Math.min(840, Math.trunc(utcOffsetMinutes)))
    : 0;
  const local = new Date(nowMs + safeOffset * 60 * 1000);
  const dd = String(local.getUTCDate()).padStart(2, '0');
  const mm = String(local.getUTCMonth() + 1).padStart(2, '0');
  const yyyy = String(local.getUTCFullYear());
  return `${dd}/${mm}/${yyyy}`;
}

/**
 * Checks whether `nowMs` falls within the recipient's awake window
 * [wakeUpMinutes, sleepMinutes] in their local timezone offset.
 * Supports overnight windows (e.g., wake 09:00, sleep 01:00).
 */
function isWithinActiveWindow(nowMs, wakeUpMinutes, sleepMinutes, utcOffsetMinutes = 0) {
  if (!Number.isFinite(wakeUpMinutes) || !Number.isFinite(sleepMinutes)) {
    return true;
  }
  const wake = ((Math.trunc(wakeUpMinutes) % 1440) + 1440) % 1440;
  const sleep = ((Math.trunc(sleepMinutes) % 1440) + 1440) % 1440;
  if (wake === sleep) return true;

  const safeOffset = Number.isFinite(utcOffsetMinutes)
    ? Math.max(-720, Math.min(840, Math.trunc(utcOffsetMinutes)))
    : 0;
  const local = new Date(nowMs + safeOffset * 60 * 1000);
  const currentMinute = local.getUTCHours() * 60 + local.getUTCMinutes();

  if (wake < sleep) {
    return currentMinute >= wake && currentMinute <= sleep;
  }
  // Overnight window (e.g. wake 09:00 = 540, sleep 01:00 = 60)
  return currentMinute >= wake || currentMinute <= sleep;
}

/**
 * Computes whether a friend is eligible for an inactivity nudge without ever
 * exposing the underlying timestamp or schedule to other users.
 */
function isInactiveForNudge({
  nowMs,
  lastDrinkAtMs,
  profileTodayDate,
  todayGoalMet,
  wakeUpMinutes,
  sleepMinutes,
  utcOffsetMinutes = 0,
  thresholdMs = DEFAULT_INACTIVITY_MS
}) {
  const recipientToday = formatLocalDateDdMmYyyy(nowMs, utcOffsetMinutes);
  if (profileTodayDate === recipientToday && todayGoalMet === true) {
    return false;
  }
  if (!isWithinActiveWindow(nowMs, wakeUpMinutes, sleepMinutes, utcOffsetMinutes)) {
    return false;
  }
  if (!Number.isFinite(lastDrinkAtMs) || lastDrinkAtMs <= 0) {
    // No recorded drink yet today; require at least 1h after wake-up before hinting
    const safeOffset = Number.isFinite(utcOffsetMinutes)
      ? Math.max(-720, Math.min(840, Math.trunc(utcOffsetMinutes)))
      : 0;
    const local = new Date(nowMs + safeOffset * 60 * 1000);
    const currentMinute = local.getUTCHours() * 60 + local.getUTCMinutes();
    const wake = Number.isFinite(wakeUpMinutes) ? ((Math.trunc(wakeUpMinutes) % 1440) + 1440) % 1440 : 480;
    const minutesSinceWake = (currentMinute - wake + 1440) % 1440;
    return minutesSinceWake >= 60;
  }
  return (nowMs - lastDrinkAtMs) >= thresholdMs;
}

/**
 * Returns remaining cooldown in whole minutes (0 when ready to send).
 */
function getCooldownRemainingMinutes(nowMs, lastSentAtMs, cooldownMs = DEFAULT_COOLDOWN_MS) {
  if (!Number.isFinite(lastSentAtMs) || lastSentAtMs <= 0) return 0;
  const elapsed = nowMs - lastSentAtMs;
  if (elapsed >= cooldownMs) return 0;
  return Math.max(1, Math.ceil((cooldownMs - elapsed) / 60000));
}

function escapeHtml(value) {
  return String(value ?? '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');
}

function resolveLang(acceptLanguageHeader) {
  const header = String(acceptLanguageHeader || '').toLowerCase();
  if (header.startsWith('pt') || header.includes('pt-')) return 'pt';
  if (header.startsWith('es') || header.includes('es-')) return 'es';
  return 'en';
}

function renderInviteHtml({ code, displayName, found, lang = 'pt' }) {
  const safeCode = escapeHtml(code);
  const safeName = escapeHtml(displayName || '');

  const copy = {
    pt: {
      title: 'Convite de Amigo — Hidrate-se',
      heading: found && safeName
        ? `${safeName} convidou você para o Hidrate-se!`
        : 'Convite de Amigo — Hidrate-se',
      subtitle: found
        ? 'Acompanhe o progresso diário de hidratação juntos, mantendo seus dados privados.'
        : 'Este código de convite não foi encontrado ou não está mais ativo.',
      codeLabel: 'Código de amigo',
      openBtn: 'Abrir no Hidrate-se',
      copyBtn: 'Copiar código',
      copiedBtn: 'Código copiado!',
      hint: 'Se o app não abrir automaticamente, copie o código acima e cole em Menu → Amigos no Hidrate-se.'
    },
    es: {
      title: 'Invitación de Amigo — Hidrate-se',
      heading: found && safeName
        ? `¡${safeName} te invitó a Hidrate-se!`
        : 'Invitación de Amigo — Hidrate-se',
      subtitle: found
        ? 'Sigan juntos su progreso diario de hidratación cuidando su privacidad.'
        : 'Este código de invitación no se encontró o ya no está activo.',
      codeLabel: 'Código de amigo',
      openBtn: 'Abrir en Hidrate-se',
      copyBtn: 'Copiar código',
      copiedBtn: '¡Código copiado!',
      hint: 'Si la app no se abre automáticamente, copia el código de arriba y pégalo en Menú → Amigos en Hidrate-se.'
    },
    en: {
      title: 'Friend Invite — Hidrate-se',
      heading: found && safeName
        ? `${safeName} invited you to Hidrate-se!`
        : 'Friend Invite — Hidrate-se',
      subtitle: found
        ? 'Track daily hydration goals together while keeping your personal data private.'
        : 'This invite code was not found or is no longer active.',
      codeLabel: 'Friend code',
      openBtn: 'Open in Hidrate-se',
      copyBtn: 'Copy code',
      copiedBtn: 'Code copied!',
      hint: 'If the app does not open automatically, copy the code above and paste it in Menu → Friends inside Hidrate-se.'
    }
  }[lang] || {};

  const deepLink = `hidratese://invite/${encodeURIComponent(code)}`;

  return `<!DOCTYPE html>
<html lang="${escapeHtml(lang)}">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1" />
  <title>${escapeHtml(copy.title)}</title>
  <style>
    :root {
      --bg: #0b1220;
      --card: #111b2e;
      --border: #1e2f4d;
      --primary: #0ea5e9;
      --primary-hover: #0284c7;
      --text: #f8fafc;
      --muted: #94a3b8;
    }
    * { box-sizing: border-box; }
    body {
      margin: 0;
      min-height: 100vh;
      font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
      background: radial-gradient(circle at top, #0f2942 0%, var(--bg) 65%);
      color: var(--text);
      display: flex;
      align-items: center;
      justify-content: center;
      padding: 20px;
    }
    .card {
      width: 100%;
      max-width: 420px;
      background: var(--card);
      border: 1px solid var(--border);
      border-radius: 22px;
      padding: 28px 24px;
      text-align: center;
      box-shadow: 0 20px 50px rgba(0, 0, 0, 0.35);
    }
    .drop {
      width: 58px;
      height: 58px;
      margin: 0 auto 14px;
      border-radius: 16px;
      background: rgba(14, 165, 233, 0.14);
      display: flex;
      align-items: center;
      justify-content: center;
      font-size: 30px;
    }
    h1 {
      margin: 0 0 10px;
      font-size: 21px;
      line-height: 1.3;
    }
    p {
      margin: 0 0 20px;
      color: var(--muted);
      font-size: 14px;
      line-height: 1.5;
    }
    .code-box {
      background: rgba(14, 165, 233, 0.08);
      border: 1px dashed rgba(14, 165, 233, 0.45);
      border-radius: 14px;
      padding: 14px;
      margin-bottom: 20px;
    }
    .code-label {
      font-size: 11px;
      text-transform: uppercase;
      letter-spacing: 0.08em;
      color: var(--muted);
      margin-bottom: 4px;
    }
    .code-value {
      font-size: 26px;
      font-weight: 800;
      letter-spacing: 0.08em;
      color: #38bdf8;
    }
    .btn {
      display: block;
      width: 100%;
      padding: 14px 16px;
      border-radius: 12px;
      border: none;
      font-size: 15px;
      font-weight: 700;
      cursor: pointer;
      text-decoration: none;
      transition: transform 0.1s ease, background 0.15s ease;
    }
    .btn:active { transform: scale(0.98); }
    .btn-primary {
      background: var(--primary);
      color: #ffffff;
      margin-bottom: 10px;
    }
    .btn-primary:hover { background: var(--primary-hover); }
    .btn-secondary {
      background: transparent;
      color: var(--text);
      border: 1px solid var(--border);
    }
    .hint {
      margin-top: 16px;
      font-size: 12px;
      color: var(--muted);
    }
  </style>
</head>
<body>
  <main class="card">
    <div class="drop" aria-hidden="true">💧</div>
    <h1>${copy.heading}</h1>
    <p>${escapeHtml(copy.subtitle)}</p>
    ${found ? `
    <div class="code-box">
      <div class="code-label">${escapeHtml(copy.codeLabel)}</div>
      <div class="code-value" id="friendCode">${safeCode}</div>
    </div>
    <a class="btn btn-primary" href="${deepLink}">${escapeHtml(copy.openBtn)}</a>
    <button class="btn btn-secondary" type="button" id="copyBtn">${escapeHtml(copy.copyBtn)}</button>
    <p class="hint">${escapeHtml(copy.hint)}</p>
    <script>
      (function () {
        var btn = document.getElementById('copyBtn');
        var code = '${safeCode}';
        var copiedLabel = ${JSON.stringify(copy.copiedBtn)};
        var originalLabel = ${JSON.stringify(copy.copyBtn)};
        if (btn) {
          btn.addEventListener('click', function () {
            if (navigator.clipboard && navigator.clipboard.writeText) {
              navigator.clipboard.writeText(code).then(function () {
                btn.textContent = copiedLabel;
                setTimeout(function () { btn.textContent = originalLabel; }, 2200);
              });
            }
          });
        }
      })();
    </script>` : ''}
  </main>
</body>
</html>`;
}

module.exports = {
  DEFAULT_INACTIVITY_MS,
  DEFAULT_COOLDOWN_MS,
  isValidFriendCode,
  normalizeFriendCode,
  isValidUuid,
  formatLocalDateDdMmYyyy,
  isWithinActiveWindow,
  isInactiveForNudge,
  getCooldownRemainingMinutes,
  escapeHtml,
  resolveLang,
  renderInviteHtml
};
