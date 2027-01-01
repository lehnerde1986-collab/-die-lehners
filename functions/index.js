/* Familien APP – Push für den Chat.
   Bei jeder neuen Chat-Nachricht bekommen die anderen Mitglieder ein Push-Signal.
   Der Server kann die Nachricht nicht lesen: er reicht nur die für jedes Handy
   verschlüsselte Vorschau (pv) weiter, das Handy entschlüsselt sie selbst. */
const functions = require('firebase-functions/v1');
const admin = require('firebase-admin');
admin.initializeApp();

exports.chatPush = functions.region('europe-west1').firestore
  .document('data/users/{code}/lehners/cmsg/{id}')
  .onCreate(async (snap, ctx) => {
    const m = snap.data() || {};
    if (!m.c || !m.f) return;
    const base = `data/users/${ctx.params.code}/lehners`;
    const db = admin.firestore();
    const chat = (await db.doc(`${base}/chats/${m.c}`).get()).data();
    if (!chat) return;
    const to = (chat.members || []).filter(x => x !== m.f);
    if (!to.length) return;
    const toks = await db.collection(`${base}/ptok`).get();
    const jobs = [];
    toks.forEach(d => {
      const t = d.data() || {};
      if (!t.token || !to.includes(t.member)) return;
      const pv = (m.pv || {})[d.id];
      jobs.push(admin.messaging().send({
        token: t.token,
        android: { priority: 'high', ttl: 86400 * 1000 },
        data: { k: 'chat', chat: String(m.c), mid: snap.id, pv: pv ? JSON.stringify(pv) : '' }
      }).catch(async e => {
        const c = (e && (e.code || e.errorInfo && e.errorInfo.code)) || '';
        if (/registration-token-not-registered|invalid-registration-token/.test(c)) await d.ref.delete().catch(() => {});
      }));
    });
    await Promise.all(jobs);
  });

/* Weitergegebenes To-Do: die Person, an die es geht, bekommt sofort ein Push-Signal.
   Inhalt holt sich das Handy selbst (nur die To-Do-ID wird mitgeschickt). */
exports.handoffPush = functions.region('europe-west1').firestore
  .document('data/users/{code}/lehners/todos/{id}')
  .onCreate(async (snap, ctx) => {
    const t = snap.data() || {};
    const ho = t.ho || {};
    if (!ho.to) return;
    const base = `data/users/${ctx.params.code}/lehners`;
    const db = admin.firestore();
    const toks = await db.collection(`${base}/ptok`).get();
    const jobs = [];
    toks.forEach(d => {
      const k = d.data() || {};
      if (!k.token || k.member !== ho.to) return;
      jobs.push(admin.messaging().send({
        token: k.token,
        android: { priority: 'high', ttl: 86400 * 1000 },
        data: { k: 'handoff', id: snap.id }
      }).catch(async e => {
        const c = (e && (e.code || e.errorInfo && e.errorInfo.code)) || '';
        if (/registration-token-not-registered|invalid-registration-token/.test(c)) await d.ref.delete().catch(() => {});
      }));
    });
    await Promise.all(jobs);
  });

/* Abhaken auf einem Handy: alle anderen Handys bekommen sofort ein stilles Signal,
   damit ihr Widget den neuen Stand zeigt (auch wenn die App geschlossen ist). */
async function sendAll(code, data) {
  const toks = await admin.firestore().collection(`data/users/${code}/lehners/ptok`).get();
  const jobs = [];
  toks.forEach(d => {
    const k = d.data() || {};
    if (!k.token) return;
    jobs.push(admin.messaging().send({ token: k.token, android: { priority: 'high', ttl: 3600 * 1000 }, data })
      .catch(async e => {
        const c = (e && (e.code || e.errorInfo && e.errorInfo.code)) || '';
        if (/registration-token-not-registered|invalid-registration-token/.test(c)) await d.ref.delete().catch(() => {});
      }));
  });
  await Promise.all(jobs);
}
/* Uhrzeit, Tag, Name oder Person geändert: die Handys holen sich den neuen Stand sofort. */
const anders = (a, b, l) => l.some(k => JSON.stringify(a[k] ?? '') !== JSON.stringify(b[k] ?? ''));
exports.todoSyncPush = functions.region('europe-west1').firestore
  .document('data/users/{code}/lehners/todos/{id}')
  .onUpdate(async (chg, ctx) => {
    const a = chg.before.data() || {}, b = chg.after.data() || {};
    if (!!a.doneOn === !!b.doneOn) { if (anders(a, b, ['text', 'due', 'time', 'whos', 'who', 'list'])) await sendAll(ctx.params.code, { k: 'poll' }); return; }
    await sendAll(ctx.params.code, { k: 'sync', c: 'todos', id: ctx.params.id, d: b.doneOn ? '1' : '0' });
  });
exports.eventSyncPush = functions.region('europe-west1').firestore
  .document('data/users/{code}/lehners/events/{id}')
  .onUpdate(async (chg, ctx) => {
    const a = chg.before.data() || {}, b = chg.after.data() || {};
    const occ = o => JSON.stringify(Object.keys(o.doneOcc || {}).sort());
    if (!!a.done === !!b.done && occ(a) === occ(b)) { if (anders(a, b, ['title', 'date', 'endDate', 'time', 'end', 'members'])) await sendAll(ctx.params.code, { k: 'poll' }); return; }
    await sendAll(ctx.params.code, { k: 'sync', c: 'events', id: ctx.params.id, d: b.done ? '1' : '0', occ: Object.keys(b.doneOcc || {}).join(',') });
  });

// Neuer Eintrag: andere Handys holen sich die Änderung sofort (stiller Abgleich)
exports.todoNewPush = functions.region('europe-west1').firestore
  .document('data/users/{code}/lehners/todos/{id}')
  .onCreate(async (snap, ctx) => { await sendAll(ctx.params.code, { k: 'poll' }); });
exports.eventNewPush = functions.region('europe-west1').firestore
  .document('data/users/{code}/lehners/events/{id}')
  .onCreate(async (snap, ctx) => { await sendAll(ctx.params.code, { k: 'poll' }); });
