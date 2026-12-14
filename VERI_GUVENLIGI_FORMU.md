# Google Play "Veri güvenliği" formu — cotx 1.1.0

Play Console → **Uygulama içeriği → Veri güvenliği**. Aşağıdaki cevaplar uygulamanın 1.1.0 kodundaki gerçek davranışa göre hazırlandı (bkz. `PRIVACY_POLICY.md`).

## Genel sorular

| Soru | Cevap |
|---|---|
| Uygulama kullanıcı verisi topluyor veya paylaşıyor mu? | **Evet** |
| Toplanan tüm veriler aktarım sırasında şifreleniyor mu? | **Evet** (HTTPS/TLS) |
| Kullanıcılar verilerinin silinmesini isteyebilir mi? | **Evet** — uygulama içinden (Profil → menü → Hesabı Sil) |
| Hesap silme bağlantısı (web) | Hesap silme talebinin **uygulama dışından** da yapılabildiği bir web sayfası adresi istenir. Gizlilik politikasının 6. bölümüne bağlantı + iletişim e-postası verilebilir (aşağıdaki not). |

> "Paylaşma" sorularının hepsine **Hayır**: Firebase (Google) bizim adımıza veri işleyen hizmet sağlayıcıdır; Play bunu "paylaşım" saymaz. Reklam ağı veya veri satışı yok.

## Toplanan veri türleri

Her biri için: **Toplanıyor ✓, Paylaşılmıyor, İşleme geçici değil.**

| Kategori → Tür | Zorunlu mu? | Amaç | Ne? |
|---|---|---|---|
| Kişisel bilgiler → **Ad** | Zorunlu | Uygulama işlevi, Hesap yönetimi | Görünen ad |
| Kişisel bilgiler → **E-posta adresi** | Zorunlu | Hesap yönetimi | Giriş e-postası |
| Kişisel bilgiler → **Kullanıcı kimlikleri** | Zorunlu | Uygulama işlevi, Hesap yönetimi | Firebase kullanıcı kimliği |
| Kişisel bilgiler → **Diğer bilgiler** | İsteğe bağlı | Uygulama işlevi | Sınıf, alan, hedef üniversite; öğretmenler için üniversite/bölüm, dersler, önyazı, sosyal bağlantılar |
| Konum → **Yaklaşık konum** | İsteğe bağlı | Uygulama işlevi | Yüz yüze ders talebinde kullanıcının yazdığı il/ilçe (cihaz konumu kullanılmaz) |
| Fotoğraflar ve videolar → **Fotoğraflar** | İsteğe bağlı | Uygulama işlevi, **Dolandırıcılık önleme, güvenlik ve uyumluluk** | Profil/soru/çözüm fotoğrafları; öğretmen doğrulama belgesi |
| Mesajlar → **Diğer uygulama içi mesajlar** | İsteğe bağlı | Uygulama işlevi | Özel mesajlar, genel sohbet |
| Uygulama etkinliği → **Uygulama etkileşimleri** | Zorunlu | Analiz | Firebase Analytics kullanım istatistikleri |
| Uygulama etkinliği → **Kullanıcının oluşturduğu diğer içerikler** | İsteğe bağlı | Uygulama işlevi | Sorular, yorumlar, ders talepleri, teklifler, ilanlar, ders programı, şikayetler, soru çözüm takibi kayıtları (yalnızca öğrencinin kendisi görür, hesapla silinir) |
| Cihaz veya diğer kimlikler → **Cihaz veya diğer kimlikler** | Zorunlu | Uygulama işlevi, Analiz, Dolandırıcılık önleme ve güvenlik | Bildirim anahtarı (FCM), Analytics uygulama örneği kimliği, App Check |

**İşaretlenmeyecekler:** Finansal bilgiler (ders ücreti ödeme bilgisi değildir; uygulamada ödeme yok), Sağlık, Kişiler, Takvim (cihaz takvimine erişilmez), Ses, Dosyalar, Web tarama geçmişi, Hassas konum.

## Dikkat edilecekler

1. **İletişim e-postası:** `PRIVACY_POLICY.md` sonundaki iletişim adresi (cotxtechnology@gmail.com); Play mağaza girişindeki "Gizlilik politikası" ve "İletişim" alanlarıyla tutarlı olmalı.
2. **Gizlilik politikası adresi:** Play Console'a verilen gizlilik politikası URL'si bu dosyanın güncel halini göstermeli (ör. GitHub'daki dosya ya da bir web sayfası).
3. **Hedef kitle (Uygulama içeriği → Hedef kitle ve içerik):** LGS öğrencileri 13–14 yaşında. Hedef yaş grubuna **13 yaş altı** seçilirse Google Play **Aileler politikası** devreye girer (Analytics ve reklam kimliği için ek kurallar, öğretmen onaylı program vb.). Hedef yaşı 13+ olarak seçmek, ama mağaza açıklamasında çocuklara yönelik dil kullanmamak gerekir.
4. **Uygulama erişimi:** İnceleme ekibi için giriş gerekiyorsa test hesabı bilgisi "Uygulama erişimi" bölümüne yazılır (öğretmen özelliklerini görebilmeleri için onaylı bir öğretmen test hesabı da faydalı olur).
