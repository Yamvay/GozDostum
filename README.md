# GözDostum — Görme Engelliler İçin Hepsi Bir Arada Yapay Zekâ Destekli Erişilebilirlik Uygulaması

**GözDostum**, Türkiye'deki görme engelli ve az gören bireyler için **TalkBack-First**, tek elle kullanılabilir ve yüksek kontrastlı (WCAG 2.2 AAA) olarak geliştirilmiş Native Android (**Kotlin + Jetpack Compose**) erişilebilirlik uygulamasıdır.

## İndir (APK)
Hazır kurulabilir **GozDostum.apk** dosyasını bu deponun **[Releases](../../releases/latest)** sayfasından doğrudan indirebilirsiniz.

---

## Öne Çıkan Özellikler

### 1. Akıllı Otomatik Kamera (Varsayılan Ekran)
- **API Anahtarı Olmadan Cihaz İçi Yapay Zekâ:** Google ML Kit (Image Labeling, Object Detection, OCR, Barkod/QR) ve renk/ışık analizi sayesinde internet veya API anahtarı olmadan Türkçe sahne betimlemesi.
- **Fotoğraf Çek & Oku (Sabit Okuma):** Metinlerin sürekli değişmesini önlemek için kareyi dondurur ve metni baştan sona kesintisiz sesli okur.
- **Belge & El Yazısı Hizalama:** Kenar yönlendirmesi ile belgeyi ortalar, kilitlenince otomatik okur.
- **Canlı Gemini 3.8 Live & Multimodal (Opsiyonel Hibrit):** Ayarlar üzerinden Android Keystore (AES-256-GCM) ile şifreli Gemini API anahtarı veya Token Broker bağlanarak gerçek zamanlı sesli-görüntülü sohbet ve dokunmatik panel/kiosk parmak rehberi.
- **Çevrimdışı Hızlı Araçlar:** Türk Lirası banknot tanıma, baskın renk adı ve karanlıkta otomatik flaş kontrolü.

### 2. Yol, Sokak, Engel Radarı & MAUN Kampüs Rehberi
- **Hibrit Engel Radarı:** Yakındaki nesne, duvar ve basamakları görsel radar çerçevesi, yönlü titreşim ve sesle uyarır.
- **Muş Alparslan Üniversitesi (MAUN) Kampüs İçi Yol Haritası:** 14 kampüs bölgesi arasında sesli komutla (*"Uygulamalı Bilimler Fakültesinden Kütüphaneye gitmek istiyorum"*) çalışan adım adım rota, olası engeller listesi, yürüyüş sırası canlı engel kamerası ve **GPS + Pusula saat yönü** (*"saat 12 yönünde, 180 metre"*) rehberi.
- **Otobüs & Tabela Okuyucu** ve **Sıcak-Soğuk Kayıp Eşya Bulucu**.

### 3. Ev, Mutfak & İlaç Güvenliği
- **İlaç Kutusu / İTS Karekod & SKT Tarayıcı** + WorkManager tabanlı **otomatik Türkçe sesli (TTS) ilaç hatırlatıcısı**.
- **Market Fiyat / SKT Okuma**, **NFC & QR Kişisel Sesli Etiketler** ve **Share-to-App** (WhatsApp/Galeri görsel ve PDF betimleme).

### 4. Destek & Acil Durum (SOS)
- Tek dokunuşla güvenilen yakını arama.
- 3 saniyelik iptal edilebilir geri sayımlı SOS (veya Ses Kısma tuşuna 3× hızlı basış): GPS konumu + 5 saniyelik ortam ses kaydı + SMS gönderimi.

---

## Mimari & Modüller
- `:core:common` — Saf Kotlin yardımcıları (`AppResult`, `TurkishTextAnalyzer`, `MaunCampusNavigator`)
- `:core:accessibility` — Türkçe TTS (`AudioFocus`), 7 desenli `HapticLanguageEngine`, `SpatialToneGenerator`, `VoiceCommandRouter`
- `:core:data` — Room veritabanı & Android Keystore (`AES-256-GCM`) şifreli ayar deposu
- `:core:ai` — Cihaz içi ML Kit motoru + `GeminiLiveSessionClient` (`gemini-3.8-live`) + `GeminiMultimodalClient` (`gemini-4-hydrogen`)
- `:app` — Jetpack Compose Material 3 UI, sıfır gecikmeli paylaşılan `SharedCameraHost`, 4 modül ekranı
