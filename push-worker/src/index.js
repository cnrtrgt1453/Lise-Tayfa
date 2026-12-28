/**
 * cotx bildirim sunucusu (Cloudflare Worker).
 *
 * Uygulama bildirimi / mesajı her zamanki gibi Firestore'a yazar (içeriği firestore.rules doğrular),
 * sonra buraya yalnızca kaydın KİMLİĞİNİ gönderir. Metin ve alıcı istekten değil, kayıttan okunur;
 * yani bu adres serbest metin göndermek için kullanılamaz.
 *
 * POST /push   Authorization: Bearer <Firebase kimlik jetonu>
 *   { "notificationIds": ["..."] }                 en çok 20
 *   { "roomId": "uidA_uidB", "messageId": "..." }
 */
import { getAccessToken, verifyIdToken } from "./auth.js";
import { Google } from "./google.js";

const MAX_IDS = 20; // Ücretsiz planda istek başına 50 dış çağrı sınırı var
const MAX_BODY = 8192;
const MAX_AGE_MS = 10 * 60 * 1000;
const REQUESTS_PER_MINUTE = 40;

// Beklemesi sorun olmayan türler; diğerleri uyuyan telefonu da uyandırır
const QUIET_TYPES = new Set(["LIKE", "FOLLOW", "NEW_QUESTION"]);

const ID = /^[A-Za-z0-9_-]{1,300}$/;
const ROOM = /^[A-Za-z0-9]{1,128}_[A-Za-z0-9]{1,128}$/;

const reply = (status, body) => Response.json(body, { status });
const str = (doc, field) => doc.fields[field]?.stringValue ?? "";

// Kaba bir fren: her Worker örneği kendi sayacını tutar
const recent = new Map();
function tooMany(uid) {
  const minute = Math.floor(Date.now() / 60000);
  if (recent.size > 5000) recent.clear();
  const entry = recent.get(uid);
  if (entry?.minute !== minute) {
    recent.set(uid, { minute, count: 1 });
    return false;
  }
  return ++entry.count > REQUESTS_PER_MINUTE;
}

/** İsteği { kind, paths } biçimine çevirir; geçersizse null */
function parseTarget(body) {
  if (Array.isArray(body?.notificationIds)) {
    const ids = [...new Set(body.notificationIds)];
    const ok = ids.length > 0 && ids.length <= MAX_IDS && ids.every((id) => typeof id === "string" && ID.test(id));
    return ok ? { kind: "notification", paths: ids.map((id) => `notifications/${id}`) } : null;
  }
  const { roomId, messageId } = body ?? {};
  if (typeof roomId === "string" && ROOM.test(roomId) && typeof messageId === "string" && ID.test(messageId)) {
    return { kind: "message", roomId, paths: [`chat_rooms/${roomId}/messages/${messageId}`] };
  }
  return null;
}

/** Kaydı gönderilecek bildirime çevirir */
function toPush(target, path, doc, uid) {
  const senderName = str(doc, "senderName").slice(0, 100);
  if (target.kind === "message") {
    return {
      path, doc, urgent: true,
      recipientId: target.roomId.split("_").find((id) => id !== uid),
      data: {
        id: `DM_${target.roomId}`, // aynı sohbetin bildirimleri tek satırda toplanır
        type: "DIRECT_MESSAGE",
        // Mesaj metni bilerek gönderilmez: kilit ekranında görünmesin
        body: `${senderName || "Bir kullanıcı"} sana mesaj gönderdi 💬`,
        questionId: "", senderId: uid, senderName,
      },
    };
  }
  const type = str(doc, "type");
  return {
    path, doc, urgent: !QUIET_TYPES.has(type),
    recipientId: str(doc, "userId"),
    data: {
      id: path.slice("notifications/".length), type, body: str(doc, "message"),
      questionId: str(doc, "questionId"), senderId: uid, senderName,
    },
  };
}

async function handlePush(request, env) {
  const account = JSON.parse(env.FIREBASE_SERVICE_ACCOUNT);
  const projectId = env.FIREBASE_PROJECT_ID;
  // Yanlış projenin anahtarı takıldıysa hiçbir şey yapma (test Worker'ı canlıya yazmasın)
  if (account.project_id !== projectId) throw new Error("service account project mismatch");

  const bearer = /^Bearer (\S+)$/.exec(request.headers.get("authorization") || "")?.[1];
  const uid = bearer ? await verifyIdToken(bearer, projectId) : null;
  if (!uid) return reply(401, { error: "unauthenticated" });
  if (tooMany(uid)) return reply(429, { error: "rate_limited" });

  const text = await request.text();
  if (text.length > MAX_BODY) return reply(413, { error: "too_large" });
  let body;
  try { body = JSON.parse(text); } catch { body = null; }
  const target = parseTarget(body);
  if (!target) return reply(400, { error: "invalid_request" });
  if (target.kind === "message" && !target.roomId.split("_").includes(uid)) return reply(403, { error: "forbidden" });

  const google = new Google(projectId, await getAccessToken(account));

  // 1. Kayıtlar: bu kullanıcının yazdığı, yeni ve daha önce gönderilmemiş olmalı
  const docs = await google.getAll(target.paths,
    ["userId", "senderId", "senderName", "type", "message", "questionId", "pushedAt"]);
  const oldest = Date.now() - MAX_AGE_MS;
  let pushes = [...docs]
    .filter(([, d]) => str(d, "senderId") === uid && !d.fields.pushedAt && Date.parse(d.createTime) >= oldest)
    .map(([path, d]) => toPush(target, path, d, uid))
    .filter((p) => p.recipientId && !p.recipientId.includes("/") && p.recipientId !== uid);
  if (!pushes.length) return reply(200, { sent: 0 });

  // 2. Alıcıların cihaz adresleri
  const infoPath = (id) => `users/${id}/private/info`;
  const infos = await google.getAll([...new Set(pushes.map((p) => infoPath(p.recipientId)))], ["fcmToken"]);
  pushes = pushes.filter((p) => {
    p.info = infos.get(infoPath(p.recipientId));
    return p.info && str(p.info, "fcmToken");
  });
  if (!pushes.length) return reply(200, { sent: 0 });

  // 3. "Gönderildi" işareti: aynı kayıt için ikinci istek (eşzamanlı olsa bile) burada elenir
  const claimed = await google.writeIfUnchanged(pushes.map((p) => ({
    path: p.path,
    fields: { pushedAt: { timestampValue: new Date().toISOString() } },
    mask: ["pushedAt"],
    updateTime: p.doc.updateTime,
  })));
  pushes = pushes.filter((_, i) => claimed[i]);

  // 4. Gönder. recipientId: uygulama, telefonda başka hesap açıksa bildirimi göstermez
  const results = await Promise.all(pushes.map((p) =>
    google.push(str(p.info, "fcmToken"), { ...p.data, recipientId: p.recipientId }, p.urgent).catch(() => "failed")));

  // 5. Geçersiz cihaz adreslerini temizle (bu arada yenilendiyse dokunma)
  const stale = new Map();
  pushes.forEach((p, i) => {
    if (results[i] === "unregistered") {
      stale.set(p.recipientId, { path: infoPath(p.recipientId), fields: {}, mask: ["fcmToken"], updateTime: p.info.updateTime });
    }
  });
  if (stale.size) await google.writeIfUnchanged([...stale.values()]).catch(() => {});

  return reply(200, { sent: results.filter((r) => r === "sent").length });
}

export default {
  async fetch(request, env) {
    const { pathname } = new URL(request.url);
    if (pathname === "/health") return reply(200, { ok: true, project: env.FIREBASE_PROJECT_ID });
    if (pathname !== "/push") return reply(404, { error: "not_found" });
    if (request.method !== "POST") return reply(405, { error: "method_not_allowed" });
    try {
      return await handlePush(request, env);
    } catch (e) {
      // JSON.parse hatası gizli anahtarın bir parçasını içerebilir: ayrıntısını yazma
      console.error(e instanceof SyntaxError ? "invalid JSON (secret or upstream)" : e.message);
      return reply(500, { error: "internal" });
    }
  },
};
