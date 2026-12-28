// Firestore REST ve FCM HTTP v1 çağrıları.

export class Google {
  constructor(projectId, accessToken) {
    this.projectId = projectId;
    this.root = `projects/${projectId}/databases/(default)/documents`;
    this.headers = { authorization: `Bearer ${accessToken}`, "content-type": "application/json" };
  }

  name(path) {
    return `${this.root}/${path}`;
  }

  async #firestore(method, body) {
    const url = `https://firestore.googleapis.com/v1/${this.root}:${method}`;
    const res = await fetch(url, { method: "POST", headers: this.headers, body: JSON.stringify(body) });
    if (!res.ok) throw new Error(`firestore ${method} ${res.status}`);
    return res.json();
  }

  /** Belgeleri tek istekte okur: yol -> { fields, createTime, updateTime }. Olmayanlar haritada yer almaz. */
  async getAll(paths, fieldPaths) {
    const rows = await this.#firestore("batchGet", {
      documents: paths.map((p) => this.name(p)),
      mask: { fieldPaths },
    });
    const result = new Map();
    for (const { found } of rows) {
      if (found) result.set(found.name.slice(this.root.length + 1), { ...found, fields: found.fields || {} });
    }
    return result;
  }

  /**
   * Belgeye yalnızca okunduğundan beri değişmediyse yazar. Her yazma için başarılı mı bilgisini döner.
   * fields boşsa mask'teki alanlar silinir.
   */
  async writeIfUnchanged(writes) {
    const res = await this.#firestore("batchWrite", {
      writes: writes.map(({ path, fields, mask, updateTime }) => ({
        update: { name: this.name(path), fields },
        updateMask: { fieldPaths: mask },
        currentDocument: { updateTime },
      })),
    });
    return writes.map((_, i) => !res.status?.[i]?.code);
  }

  /** "sent", "unregistered" (cihaz adresi artık geçersiz) ya da "failed" */
  async push(token, data, urgent) {
    const res = await fetch(`https://fcm.googleapis.com/v1/projects/${this.projectId}/messages:send`, {
      method: "POST",
      headers: this.headers,
      body: JSON.stringify({
        message: { token, data, android: { priority: urgent ? "HIGH" : "NORMAL", ttl: "86400s" } },
      }),
    });
    if (res.ok) return "sent";
    const error = await res.json().catch(() => null);
    const gone = error?.error?.details?.some((d) => d.errorCode === "UNREGISTERED");
    if (!gone) console.warn(`fcm ${res.status}`);
    return gone ? "unregistered" : "failed";
  }
}
