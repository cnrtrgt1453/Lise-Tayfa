package com.cotx.app.util

import com.google.firebase.firestore.QuerySnapshot

/**
 * Sorgu sonucundaki belgeleri modele çevirir; türü bozuk belgeleri atlar.
 *
 * `toObjects` tek bir bozuk belgede (ör. tarih alanında metin) hata fırlatır. Snapshot dinleyicisinde
 * bu hata yakalanmaz ve uygulama çöker; böylece başka bir kullanıcının yazdığı tek bir kayıt, onu
 * okuyan herkesin uygulamasını kapatabilirdi. Bu yardımcı yalnızca o belgeyi listeden çıkarır.
 */
inline fun <reified T : Any> QuerySnapshot.safeObjects(): List<T> =
    documents.mapNotNull { doc -> runCatching { doc.toObject(T::class.java) }.getOrNull() }
