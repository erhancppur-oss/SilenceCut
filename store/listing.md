# Play listing – SilenceCut

## en-US
**Title (30):** SilenceCut: Remove Silence
**Short (80):** Cut the pauses out of lectures, meetings and voice notes. Works offline.

**Full:**
SilenceCut removes the silent parts of long recordings, so a 2-hour lecture becomes a much shorter one you can actually listen to.

• One tap – choose an audio file (MP3, M4A, WAV, OGG, AMR, FLAC…) or share a voice note from WhatsApp or your voice recorder straight to SilenceCut.
• Three ready modes – Light (cuts gaps longer than 1.5 s), Normal (0.8 s) and Aggressive (0.4 s).
• Advanced settings – silence threshold (-50 to -20 dB), minimum silence length, word padding so no word ever loses its first or last sound, and an automatic threshold for noisy classrooms.
• Long files welcome – 1–2 hour recordings keep processing in the background, even with the screen off, with progress in the notification and a cancel button.
• See what you saved – "1:45:00 → 0:52:10 (50 % shorter)", listen to the result right in the app, save it to Music/SilenceCut or share it to WhatsApp, Drive and more.
• Smooth cuts – every cut gets a tiny fade, so there are no clicks.
• English and Turkish; starts in your phone's language. Light and dark theme with Material You colors.

Privacy: your recordings are processed entirely on your phone and never uploaded. The internet is used only to show ads.

## tr-TR
**Başlık:** SilenceCut: Sessizliği Kes
**Kısa:** Ders, toplantı ve sesli notlardaki boşlukları tek dokunuşla kes. İnternetsiz çalışır.

**Tam açıklama:**
SilenceCut uzun kayıtlardaki sessiz kısımları temizler; 2 saatlik bir ders kaydı, gerçekten dinleyebileceğin kadar kısalır.

• Tek dokunuş – bir ses dosyası seç (MP3, M4A, WAV, OGG, AMR, FLAC…) ya da WhatsApp'taki veya ses kaydedicideki bir kaydı "Paylaş" ile doğrudan SilenceCut'a gönder.
• Üç hazır mod – Hafif (1,5 sn'den uzun boşluklar), Normal (0,8 sn) ve Agresif (0,4 sn).
• Gelişmiş ayarlar – sessizlik eşiği (-50 ile -20 dB arası), minimum sessizlik süresi, kelimelerin başı/sonu kesilmesin diye kelime payı ve gürültülü sınıflar için otomatik eşik.
• Uzun dosyalar sorun değil – 1-2 saatlik kayıtlar ekran kapalıyken bile arka planda işlenir; ilerleme ve iptal düğmesi bildirimde.
• Kazancını gör – "1:45:00 → 0:52:10 (%50 daha kısa)", sonucu uygulamada dinle, Music/SilenceCut klasörüne kaydet ya da WhatsApp, Drive ve diğerlerine paylaş.
• Pürüzsüz kesim – her kesime küçük bir geçiş eklenir, tık sesi olmaz.
• Türkçe ve İngilizce; telefonunun diliyle açılır. Material You renkleriyle açık ve koyu tema.

Gizlilik: kayıtların tamamen telefonunda işlenir, hiçbir yere yüklenmez. İnternet yalnızca reklam göstermek için kullanılır.

## Foreground service declaration (Play Console)
Feature: removing silence from a long audio recording (lectures/meetings of 1–2 hours) that the user picked. After the user taps "Remove silence", the app decodes the file, finds the pauses and re-encodes the shortened audio on the device. This takes several minutes and must not stop when the screen turns off or the user leaves the app, so it runs as a user-initiated foreground service (type mediaProcessing on Android 15+, dataSync on Android 14) with an ongoing progress notification and a Cancel button. The service stops itself as soon as the file is finished or cancelled.
Video: https://erhancppur-oss.github.io/SilenceCut/fgs-demo.mp4
