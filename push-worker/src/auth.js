// Firebase kimlik jetonu doğrulaması ve Google hizmet hesabı erişim jetonu (yalnızca WebCrypto).

const JWKS_URL = "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com";
const TOKEN_URL = "https://oauth2.googleapis.com/token";
const SCOPES = "https://www.googleapis.com/auth/datastore https://www.googleapis.com/auth/firebase.messaging";
const RSA = { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" };

const encoder = new TextEncoder();
const decoder = new TextDecoder();

// Aynı Worker örneği yaşadığı sürece yeniden kullanılır
let jwksCache = { keys: null, expiresAt: 0 };
let accessCache = { token: "", email: "", expiresAt: 0 };

export function resetCaches() {
  jwksCache = { keys: null, expiresAt: 0 };
  accessCache = { token: "", email: "", expiresAt: 0 };
}

function fromBase64(text) {
  return Uint8Array.from(atob(text), (c) => c.charCodeAt(0));
}

function fromBase64Url(text) {
  return fromBase64(text.replace(/-/g, "+").replace(/_/g, "/"));
}

function toBase64Url(bytes) {
  let s = "";
  for (const b of bytes) s += String.fromCharCode(b);
  return btoa(s).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

async function getKeys(now) {
  if (jwksCache.keys && jwksCache.expiresAt > now) return jwksCache.keys;
  const res = await fetch(JWKS_URL);
  if (!res.ok) throw new Error(`jwks ${res.status}`);
  const maxAge = Number(/max-age=(\d+)/.exec(res.headers.get("cache-control") || "")?.[1] || 3600);
  jwksCache = { keys: (await res.json()).keys, expiresAt: now + maxAge };
  return jwksCache.keys;
}

/** Geçerliyse kullanıcının UID'sini, değilse null döner. Google'a ulaşılamazsa hata fırlatır. */
export async function verifyIdToken(token, projectId) {
  const parts = token.split(".");
  if (parts.length !== 3) return null;

  let header, claims, signature;
  try {
    header = JSON.parse(decoder.decode(fromBase64Url(parts[0])));
    claims = JSON.parse(decoder.decode(fromBase64Url(parts[1])));
    signature = fromBase64Url(parts[2]);
  } catch {
    return null;
  }

  const now = Math.floor(Date.now() / 1000);
  const claimsOk = header?.alg === "RS256"
    && claims?.aud === projectId
    && claims.iss === `https://securetoken.google.com/${projectId}`
    && typeof claims.sub === "string" && claims.sub !== "" && claims.sub.length <= 128
    && claims.exp > now
    && claims.iat <= now + 60
    && claims.auth_time <= now + 60;
  if (!claimsOk) return null;

  const jwk = (await getKeys(now)).find((k) => k.kid === header.kid);
  if (!jwk) return null;
  const key = await crypto.subtle.importKey("jwk", { kty: jwk.kty, n: jwk.n, e: jwk.e }, RSA, false, ["verify"]);
  const valid = await crypto.subtle.verify(RSA, key, signature, encoder.encode(`${parts[0]}.${parts[1]}`));
  return valid ? claims.sub : null;
}

/** Hizmet hesabı anahtarıyla kısa ömürlü (1 saat) Google erişim jetonu alır */
export async function getAccessToken(account) {
  const now = Math.floor(Date.now() / 1000);
  if (accessCache.email === account.client_email && accessCache.expiresAt > now + 60) return accessCache.token;

  const encode = (obj) => toBase64Url(encoder.encode(JSON.stringify(obj)));
  const unsigned = `${encode({ alg: "RS256", typ: "JWT" })}.${encode({
    iss: account.client_email, scope: SCOPES, aud: TOKEN_URL, iat: now, exp: now + 3600,
  })}`;
  const der = fromBase64(account.private_key.replace(/-----[^-]+-----|\s/g, ""));
  const key = await crypto.subtle.importKey("pkcs8", der, RSA, false, ["sign"]);
  const signature = new Uint8Array(await crypto.subtle.sign(RSA, key, encoder.encode(unsigned)));

  const res = await fetch(TOKEN_URL, {
    method: "POST",
    headers: { "content-type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion: `${unsigned}.${toBase64Url(signature)}`,
    }).toString(),
  });
  if (!res.ok) throw new Error(`oauth ${res.status}`);
  const json = await res.json();
  accessCache = { token: json.access_token, email: account.client_email, expiresAt: now + json.expires_in };
  return accessCache.token;
}
