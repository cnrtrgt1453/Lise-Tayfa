# cotx bildirim sunucusu (test)

Uygulama kapalıyken de telefona bildirim gönderen küçük Cloudflare Worker. Veriler Firebase'de kalır.
Şu an **yalnızca `cotx-test`** projesine ayarlıdır; canlı derlemede adres boş olduğu için hiç istek gitmez.

## Nasıl çalışır?

1. Uygulama bildirimi ya da mesajı Firestore'a yazar (`firestore.rules` doğrular).
2. `PushRelay.kt`, Worker'a yalnızca kaydın kimliğini gönderir.
3. Worker kullanıcının Firebase jetonunu doğrular. Kaydı gerçekten o kişinin yazdığını, kaydın 10 dakikadan
   yeni olduğunu ve daha önce gönderilmediğini kontrol eder (`pushedAt` alanı).
4. Alıcının cihaz adresini `users/{uid}/private/info` belgesinden okur ve FCM ile yollar.

Özel mesajın metni bildirime konmaz; "Ayşe sana mesaj gönderdi" yazar.

## Kurulum

### 1. Firebase anahtarı (cotx-test)

1. [Google Cloud Console](https://console.cloud.google.com/) içinde üstten **cotx-test** projesini seç.
   `cotx-c167c` canlı projedir, onu seçme.
2. **APIs & Services > Library**: "Firebase Cloud Messaging API" etkin olmalı.
3. **IAM & Admin > Service Accounts > Create service account**: adı `cotx-push`.
4. Yalnızca şu iki rolü ver:
   - **Cloud Datastore User**
   - **Firebase Cloud Messaging API Admin**
5. Hesabı aç, **Keys > Add key > Create new key > JSON**. Dosyayı proje klasörünün **dışına** kaydet.

Bu dosya veritabanına erişim verir. Kimseye gönderme, sohbete yapıştırma, depoya ekleme.

### 2. Cloudflare

Ücretsiz bir [Cloudflare hesabı](https://dash.cloudflare.com/sign-up) aç. Sonra PowerShell'de, `push-worker` klasöründe:

```powershell
npx wrangler@4 login
```

```powershell
npx wrangler@4 deploy
```

Çıktıdaki `https://cotx-push-test.<adın>.workers.dev` adresini not al. Sonra anahtarı yükle (yolu kendi dosyana göre değiştir):

```powershell
Get-Content -Raw "C:\guvenli-klasor\anahtar.json" | npx wrangler@4 secret put FIREBASE_SERVICE_ACCOUNT
```

Yükledikten sonra JSON dosyasını silebilirsin; gerekirse yenisi oluşturulur.

Tarayıcıda `<adres>/health` açılınca `{"ok":true,"project":"cotx-test"}` görünmeli.

### 3. Uygulama

`android/local.properties` dosyasına (depoya girmez) bir satır ekle, sonra debug derlemesini iki cihaza kur:

```properties
push.relay.test.url=https://cotx-push-test.<adın>.workers.dev
```

## Deneme listesi

Önce güncel `firestore.rules` `cotx-test` projesinde yayınlanmış olmalı. İki cihazda iki ayrı hesapla:

- [ ] B uygulamayı son uygulamalardan kaydırıp kapatsın; A, B'nin sorusuna çözüm yazsın: B'ye bildirim gelir, dokununca soru açılır.
- [ ] A, kapalı durumdaki B'ye mesaj atsın: bildirim gelir, dokununca sohbet açılır.
- [ ] B'nin uygulaması arka planda açıkken aynı olay **tek** bildirim olarak görünür.
- [ ] B çıkış yapsın: ona artık bildirim gösterilmez.
- [ ] Öğretmen ders daveti göndersin: bildirim Derslerim'i açar.

Ayarlardan "Zorla durdur" yapılan uygulamaya, yeniden açılana kadar Android bildirim iletmez. Bu normaldir.

Sorun olursa sunucu kayıtlarını izle:

```powershell
npx wrangler@4 tail
```

## Test

```powershell
npm test
```

## Sınırlar

- Cloudflare ücretsiz plan: günde 100.000 istek, istek başına 50 dış çağrı (bu yüzden en çok 20 bildirim bir arada).
- Her bildirim Firestore'da ek olarak yaklaşık 2 okuma ve 1 yazma kullanır.
- Gönderenin bağlantısı kayıt yazıldıktan hemen sonra koparsa anlık bildirim gitmez; kayıt uygulamada görünür.

## Canlıya geçmeden önce

- Ayrı bir Worker ve canlı projeye ait ayrı anahtar.
- Worker'da App Check doğrulaması (test projesinde App Check yok).
- `PRIVACY_POLICY.md` ve Play veri güvenliği formunda Cloudflare'in belirtilmesi.
