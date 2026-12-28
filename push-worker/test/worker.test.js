import test, { beforeEach } from "node:test";
import assert from "node:assert/strict";
import { generateKeyPairSync, createSign, createVerify } from "node:crypto";
import worker from "../src/index.js";
import { resetCaches } from "../src/auth.js";

// Google tarafı taklit edilir; imzalar gerçek RSA anahtarlarıyla atılıp doğrulanır.
const MAX_IDS = 20;
const PROJECT = "cotx-test";
const ROOT = `projects/${PROJECT}/databases/(default)/documents/`;
const user = generateKeyPairSync("rsa", { modulusLength: 2048 });
const stranger = generateKeyPairSync("rsa", { modulusLength: 2048 });
const service = generateKeyPairSync("rsa", { modulusLength: 2048 });

const account = {
  project_id: PROJECT,
  client_email: "push@cotx-test.iam.gserviceaccount.com",
  private_key: service.privateKey.export({ type: "pkcs8", format: "pem" }),
};
const env = { FIREBASE_PROJECT_ID: PROJECT, FIREBASE_SERVICE_ACCOUNT: JSON.stringify(account) };

let db, sent, fcmReply, version, uidCounter = 0;
const s = (v) => ({ stringValue: v });

function put(path, fields, ageMs = 0) {
  const t = new Date(Date.now() - ageMs).toISOString();
  db.set(path, { fields, createTime: t, updateTime: `v${++version}` });
}

function idToken(uid, { claims = {}, key = user.privateKey } = {}) {
  const now = Math.floor(Date.now() / 1000);
  const enc = (o) => Buffer.from(JSON.stringify(o)).toString("base64url");
  const unsigned = `${enc({ alg: "RS256", kid: "k1" })}.${enc({
    aud: PROJECT, iss: `https://securetoken.google.com/${PROJECT}`, sub: uid,
    iat: now, auth_time: now, exp: now + 3600, ...claims,
  })}`;
  return `${unsigned}.${createSign("RSA-SHA256").update(unsigned).sign(key, "base64url")}`;
}

async function call(token, body, e = env) {
  const res = await worker.fetch(new Request("https://w/push", {
    method: "POST",
    headers: token ? { authorization: `Bearer ${token}` } : {},
    body: typeof body === "string" ? body : JSON.stringify(body),
  }), e);
  return { status: res.status, body: await res.json() };
}

globalThis.fetch = async (url, init) => {
  if (url.includes("/jwk/")) {
    return Response.json({ keys: [{ ...user.publicKey.export({ format: "jwk" }), kid: "k1" }] });
  }
  if (url.includes("oauth2")) {
    const [h, c, sig] = new URLSearchParams(init.body).get("assertion").split(".");
    assert.ok(createVerify("RSA-SHA256").update(`${h}.${c}`).verify(service.publicKey, sig, "base64url"));
    return Response.json({ access_token: "at", expires_in: 3600 });
  }
  assert.equal(init.headers.authorization, "Bearer at");
  const body = JSON.parse(init.body);
  if (url.endsWith(":batchGet")) {
    return Response.json(body.documents.map((name) => {
      const doc = db.get(name.slice(ROOT.length));
      return doc ? { found: { name, ...doc } } : { missing: name };
    }));
  }
  if (url.endsWith(":batchWrite")) {
    return Response.json({
      status: body.writes.map((w) => {
        const doc = db.get(w.update.name.slice(ROOT.length));
        if (doc.updateTime !== w.currentDocument.updateTime) return { code: 9 };
        const fields = { ...doc.fields };
        for (const f of w.updateMask.fieldPaths) {
          if (w.update.fields[f]) fields[f] = w.update.fields[f]; else delete fields[f];
        }
        db.set(w.update.name.slice(ROOT.length), { ...doc, fields, updateTime: `v${++version}` });
        return {};
      }),
    });
  }
  if (url.endsWith("messages:send")) {
    sent.push(body.message);
    return fcmReply();
  }
  throw new Error(`unexpected ${url}`);
};

let me;
beforeEach(() => {
  resetCaches();
  db = new Map(); sent = []; version = 0;
  me = `sender${++uidCounter}`; // hız sınırı testler arasında karışmasın
  fcmReply = () => Response.json({ name: "ok" });
  put("users/bob/private/info", { fcmToken: s("bob-token"), email: s("bob@example.com") });
});

const notif = (id, extra = {}, age) => put(`notifications/${id}`, {
  userId: s("bob"), senderId: s(me), senderName: s("Ayşe"), type: s("COMMENT"),
  message: s("Ayşe soruna yeni bir çözüm ekledi 💬"), questionId: s("q1"), ...extra,
}, age);

test("bildirim kayıttaki metinle doğru cihaza gider ve işaretlenir", async () => {
  notif("n1");
  assert.deepEqual(await call(idToken(me), { notificationIds: ["n1"] }), { status: 200, body: { sent: 1 } });
  assert.equal(sent[0].token, "bob-token");
  assert.equal(sent[0].android.priority, "HIGH");
  assert.deepEqual(sent[0].data, {
    id: "n1", type: "COMMENT", body: "Ayşe soruna yeni bir çözüm ekledi 💬",
    questionId: "q1", senderId: me, senderName: "Ayşe", recipientId: "bob",
  });
  assert.ok(db.get("notifications/n1").fields.pushedAt);
});

test("aynı kayıt art arda ya da aynı anda istense de bir kez gönderilir", async () => {
  notif("n1"); notif("n2");
  await call(idToken(me), { notificationIds: ["n1"] });
  assert.equal((await call(idToken(me), { notificationIds: ["n1"] })).body.sent, 0);
  await Promise.all([1, 2, 3].map(() => call(idToken(me), { notificationIds: ["n2"] })));
  assert.equal(sent.length, 2);
});

test("başkasının, eski ya da olmayan kayıt gönderilmez", async () => {
  notif("other", { senderId: s("mallory") });
  notif("old", {}, 11 * 60 * 1000);
  const r = await call(idToken(me), { notificationIds: ["other", "old", "missing"] });
  assert.deepEqual(r, { status: 200, body: { sent: 0 } });
  assert.equal(sent.length, 0);
});

test("beğeni gibi türler normal öncelikle gider", async () => {
  notif("n1", { type: s("LIKE") });
  await call(idToken(me), { notificationIds: ["n1"] });
  assert.equal(sent[0].android.priority, "NORMAL");
});

test("özel mesajda metin gönderilmez, alıcı oda kimliğinden bulunur", async () => {
  const room = [me, "bob"].sort().join("_");
  put(`chat_rooms/${room}/messages/m1`, { senderId: s(me), senderName: s("Ayşe"), text: s("gizli metin") });
  assert.equal((await call(idToken(me), { roomId: room, messageId: "m1" })).body.sent, 1);
  assert.equal(sent[0].data.recipientId, "bob");
  assert.equal(sent[0].data.type, "DIRECT_MESSAGE");
  assert.ok(!JSON.stringify(sent[0]).includes("gizli metin"));
});

test("odada olmayan kişi mesaj bildirimi isteyemez", async () => {
  assert.equal((await call(idToken(me), { roomId: "alice_bob", messageId: "m1" })).status, 403);
});

test("geçersiz kimlik jetonları reddedilir", async () => {
  const past = Math.floor(Date.now() / 1000) - 10;
  const bad = [
    null, "a.b.c", "abc",
    idToken(me, { key: stranger.privateKey }),
    idToken(me, { claims: { aud: "cotx-c167c" } }),
    idToken(me, { claims: { iss: "https://securetoken.google.com/cotx-c167c" } }),
    idToken(me, { claims: { exp: past } }),
    idToken(me, { claims: { sub: "" } }),
  ];
  for (const t of bad) assert.equal((await call(t, { notificationIds: ["n1"] })).status, 401);
});

test("bozuk istekler reddedilir", async () => {
  const bad = ["{", "null", {}, { notificationIds: [] }, { notificationIds: ["../users/bob"] }, { notificationIds: [5] },
    { notificationIds: Array.from({ length: MAX_IDS + 1 }, (_, i) => `n${i}`) }, { roomId: "a_b/c", messageId: "m" }];
  for (const b of bad) assert.equal((await call(idToken(me), b)).status, 400);
  assert.equal((await call(idToken(me), "x".repeat(9000))).status, 413);
});

test("cihaz adresi geçersizse silinir, e-posta kalır", async () => {
  notif("n1");
  fcmReply = () => Response.json({ error: { details: [{ errorCode: "UNREGISTERED" }] } }, { status: 404 });
  assert.equal((await call(idToken(me), { notificationIds: ["n1"] })).body.sent, 0);
  const { fields } = db.get("users/bob/private/info");
  assert.equal(fields.fcmToken, undefined);
  assert.equal(fields.email.stringValue, "bob@example.com");
});

test("başka projenin anahtarıyla çalışmaz", async () => {
  notif("n1");
  const e = { ...env, FIREBASE_SERVICE_ACCOUNT: JSON.stringify({ ...account, project_id: "cotx-c167c" }) };
  assert.equal((await call(idToken(me), { notificationIds: ["n1"] }, e)).status, 500);
  assert.equal(sent.length, 0);
});

test("çok sık istek yavaşlatılır", async () => {
  let last;
  for (let i = 0; i < 90; i++) last = await call(idToken(me), { notificationIds: ["yok"] });
  assert.equal(last.status, 429);
});
