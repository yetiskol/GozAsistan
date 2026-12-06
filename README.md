# Göz Asistan — görme engelliler için Android asistan (sürüm 0.1)

Kotlin + Jetpack Compose ile yazılmış, Türkçe konuşan bir Android asistan uygulaması.

## Bu sürümde olanlar

| Özellik | Durum | Nasıl çalışır |
| --- | --- | --- |
| Ana ekran | Hazır | 6 büyük düğme. TalkBack kapalıyken ilk dokunuş adını söyler, ikinci dokunuş açar. TalkBack açıkken normal TalkBack davranışı. |
| Yazıyı sesli okuma | Hazır | Kamera + ML Kit (cihazda, internetsiz). Yazı kenardaysa yön tarif eder, aynı yazıyı tekrar okumaz. Fener, Dur/Devam, Tekrar oku. |
| Sesli mesaj bildirimi | Hazır | WhatsApp, WhatsApp Business, Telegram, SMS. "Ahmet'ten WhatsApp mesajı geldi. Okumamı ister misiniz?" Uygulama açıkken "evet / hayır" sesle cevaplanır; arka plandayken "okumak için dokunun" bildirimi çıkar. |
| Favori kişileri arama | Hazır | Rehberden kişi ekleme, iki dokunuşla arama, silme modu. |
| Saat, tarih, pil | Hazır | Tek dokunuşla sesli söyler. |
| Ayarlar | Hazır | Konuşma hızı, mesaj okuma aç/kapat, okumadan önce sor, Türkçe ses paketi, sesi dene. |
| Sahne betimleme (bulut) | Sonraki adım | Bulut sağlayıcısı ve köprü sunucu seçimi gerekiyor. |

## APK nasıl alınır

Bu depoya her dosya değişikliğinde GitHub, APK dosyasını kendisi derler:

1. Yukarıdaki **Actions** sekmesine girin.
2. En üstteki yeşil tikli **APK oluştur** çalışmasına tıklayın.
3. Sayfanın altındaki **Artifacts** bölümünden **GozAsistan-apk** dosyasını indirin, zip'i açın.
4. İçindeki `app-debug.apk` dosyasını telefona gönderip yükleyin.

## İlk kullanımda yapılacaklar

- **Mesajlar** bölümünde "Bildirim erişimini aç" → listede Göz Asistan'ı açın.
- "Mikrofon ve bildirim izni ver" → izin verin (sesli evet/hayır için).
- **Ayarlar > Türkçe ses paketi**: telefonda Türkçe ses yoksa buradan yükleyin.
- Bazı telefonlarda (Xiaomi, Huawei, Oppo, Samsung) pil tasarrufu bildirim dinleyiciyi kapatabilir: telefonun Ayarlar > Pil bölümünden Göz Asistan için kısıtlamayı kaldırın.

## Test listesi

- [ ] TalkBack kapalı: her düğmeye bir kez dokununca adı okunuyor mu, ikinci dokunuşta açılıyor mu?
- [ ] TalkBack açık: düğmeler doğru adlarla okunuyor, iki kez dokununca açılıyor mu?
- [ ] Yazı okuma: ilaç kutusu, market etiketi, Türkçe karakterli (ç ğ ı ö ş ü) bir tabela.
- [ ] Loş ışıkta fener düğmesi.
- [ ] Uygulama açıkken bir WhatsApp mesajı: soru soruluyor mu, "evet" deyince okuyor mu?
- [ ] Uygulama arka plandayken: duyuru + "okumak için dokunun" bildirimi geliyor mu?
- [ ] Favori kişi ekleme ve arama.
- [ ] Tablette düğmeler büyük ve aynı sırada mı?

## Bilinen sınırlar (bu sürüm)

- Mesajlar yalnız bellekte tutulur; uygulama kapanınca liste silinir (gizlilik için bilinçli seçim).
- Uygulama arka plandayken sesli "evet" cevabı dinlenemez; Android buna izin vermiyor. Bildirime dokunarak okutulur.
- Mesaja sesle yanıt verme henüz yok.
- Sahne betimleme, sesli kitap, nesne/para tanıma ve navigasyon sonraki sürümlerde.
