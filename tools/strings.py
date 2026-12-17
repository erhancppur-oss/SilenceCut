# Generates app/src/main/res/values*/strings.xml from one table.
# Run: python tools/strings.py   (from the project root)
# Every key needs every language; the script fails if one is missing.
import os
import sys
from xml.sax.saxutils import escape

# key: (English, Turkish)
S = {
    "app_name": ("SilenceCut", "SilenceCut"),
    "more": ("More", "Diğer"),
    "privacy_policy": ("Privacy policy", "Gizlilik politikası"),
    "ad_privacy": ("Ad privacy choices", "Reklam gizlilik seçenekleri"),
    "home_title": ("Cut the silence out of long recordings", "Uzun kayıtlardaki sessizliği kes"),
    "home_subtitle": ("Lectures, meetings, voice notes: pauses are removed on your phone, nothing is uploaded.",
                      "Ders, toplantı, sesli not: boşluklar telefonunda temizlenir, hiçbir şey internete yüklenmez."),
    "pick_file": ("Choose audio file", "Ses Dosyası Seç"),
    "home_share_hint": ("Tip: you can also “Share” a voice note from WhatsApp or your recorder to SilenceCut.",
                        "İpucu: WhatsApp'tan veya ses kaydediciden bir kaydı SilenceCut'a “Paylaş” ile de gönderebilirsin."),
    "processing_now": ("Processing: %1$s", "İşleniyor: %1$s"),
    "recent": ("Recent", "Son işlenenler"),
    "recent_empty": ("Processed files will show up here.", "İşlenen dosyalar burada görünecek."),
    "file_missing": ("This file is no longer on the phone.", "Bu dosya artık telefonda yok."),
    "delete": ("Delete", "Sil"),
    "saved_short": ("−%1$d%%", "−%%%1$d"),
    "percent": ("%1$d%%", "%%%1$d"),

    "process_title": ("Remove silence", "Sessizliği kes"),
    "back": ("Back", "Geri"),
    "no_file": ("No file selected", "Dosya seçilmedi"),
    "preparing": ("Preparing the file…", "Dosya hazırlanıyor…"),
    "file_meta": ("%1$s · %2$s", "%1$s · %2$s"),
    "mode": ("Mode", "Mod"),
    "mode_light": ("Light", "Hafif"),
    "mode_normal": ("Normal", "Normal"),
    "mode_aggressive": ("Aggressive", "Agresif"),
    "mode_light_desc": ("Only gaps longer than 1.5 seconds are cut.", "Yalnızca 1,5 saniyeden uzun boşluklar kesilir."),
    "mode_normal_desc": ("Gaps longer than 0.8 seconds are cut. Best for most recordings.",
                         "0,8 saniyeden uzun boşluklar kesilir. Çoğu kayıt için en iyisi."),
    "mode_aggressive_desc": ("Gaps longer than 0.4 seconds are cut. Fastest listening.",
                             "0,4 saniyeden uzun boşluklar kesilir. En hızlı dinleme."),
    "mode_custom": ("Custom settings", "Özel ayarlar"),
    "advanced": ("Advanced settings", "Gelişmiş ayarlar"),
    "auto_threshold": ("Automatic threshold", "Otomatik eşik"),
    "auto_threshold_desc": ("Measures the background noise first. Good for noisy classrooms.",
                            "Önce arka plan gürültüsünü ölçer. Gürültülü sınıflar için iyi."),
    "threshold": ("Silence threshold", "Sessizlik eşiği"),
    "threshold_hint": ("Quieter than this counts as silence. Raise it for noisy recordings.",
                       "Bundan sessiz olan kısımlar boşluk sayılır. Gürültülü kayıtlarda yükselt."),
    "min_silence": ("Minimum silence", "Minimum sessizlik süresi"),
    "min_silence_hint": ("Only pauses at least this long are shortened.", "Yalnızca en az bu kadar süren boşluklar kısaltılır."),
    "padding": ("Word padding", "Kelime payı"),
    "padding_hint": ("Kept before and after every cut so words are never clipped.",
                     "Her kesimin önünde ve arkasında bırakılır; kelimelerin başı/sonu kesilmez."),
    "reset_defaults": ("Reset to defaults", "Varsayılana dön"),
    "cut_silence": ("Remove silence", "Sessizliği Kes"),
    "phase_analyzing": ("Finding the pauses…", "Boşluklar bulunuyor…"),
    "phase_cutting": ("Cutting and saving…", "Kesiliyor ve kaydediliyor…"),
    "screen_off_hint": ("You can lock the screen or leave the app: it keeps going in the background.",
                        "Ekranı kilitleyebilir ya da uygulamadan çıkabilirsin: işlem arka planda sürer."),
    "cancel": ("Cancel", "İptal"),
    "cancelled": ("Cancelled.", "İptal edildi."),
    "ok": ("OK", "Tamam"),
    "err_unsupported": ("This file can't be read. Try an MP3, M4A, WAV or OGG file.",
                        "Bu dosya okunamadı. MP3, M4A, WAV veya OGG bir dosya dene."),
    "err_nothing_left": ("The whole recording is quieter than the threshold. Lower the silence threshold in advanced settings.",
                         "Kaydın tamamı eşikten sessiz. Gelişmiş ayarlardan sessizlik eşiğini düşür."),
    "err_no_space": ("Not enough free space on the phone.", "Telefonda yeterli boş alan yok."),
    "err_timeout": ("Android stopped the background work. Open the app and try again.",
                    "Android arka plan işini durdurdu. Uygulamayı açıp tekrar dene."),
    "err_unknown": ("Something went wrong while processing. Please try again.",
                    "İşlem sırasında bir sorun oldu. Lütfen tekrar dene."),

    "result_title": ("Done", "Hazır"),
    "saved_percent": ("You saved %1$d%% of the time!", "%%%1$d zaman kazandın!"),
    "nothing_cut": ("No long pauses found.", "Uzun boşluk bulunamadı."),
    "result_meta": ("%1$d pauses cut · %2$s saved · %3$s", "%1$d boşluk kesildi · %2$s kazanç · %3$s"),
    "play": ("Play", "Oynat"),
    "pause": ("Pause", "Duraklat"),
    "save": ("Save", "Kaydet"),
    "share": ("Share", "Paylaş"),
    "saved_to": ("Saved to %1$s", "Kaydedildi: %1$s"),
    "save_failed": ("Could not save the file.", "Dosya kaydedilemedi."),
    "retry_settings": ("Try other settings", "Farklı ayarla dene"),

    "notif_working_title": ("Removing silence…", "Sessizlik kesiliyor…"),
    "notif_working_text": ("%1$s · %2$d%%", "%1$s · %%%2$d"),
    "notif_done_title": ("Ready: %1$d%% shorter", "Hazır: %%%1$d daha kısa"),
    "channel_progress": ("Processing progress", "İşlem ilerlemesi"),
    "channel_done": ("Finished files", "Biten dosyalar"),
}

LANGS = {"en": "values", "tr": "values-tr"}


def xml_value(v: str) -> str:
    v = escape(v).replace("'", "\\'").replace('"', '\\"')
    return v


def main():
    root = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "res")
    for i, (lang, folder) in enumerate(LANGS.items()):
        lines = ['<?xml version="1.0" encoding="utf-8"?>', "<!-- Generated by tools/strings.py: edit the table there. -->", "<resources>"]
        for key, vals in S.items():
            if len(vals) != len(LANGS) or not vals[i]:
                sys.exit(f"missing {lang} for {key}")
            if key == "app_name" and lang != "en":
                continue  # brand name, not translated
            extra = ' translatable="false"' if key == "app_name" else ""
            lines.append(f'    <string name="{key}"{extra}>{xml_value(vals[i])}</string>')
        lines.append("</resources>")
        d = os.path.join(root, folder)
        os.makedirs(d, exist_ok=True)
        with open(os.path.join(d, "strings.xml"), "w", encoding="utf-8", newline="\n") as f:
            f.write("\n".join(lines) + "\n")
    print(f"{len(S)} strings x {len(LANGS)} languages")


if __name__ == "__main__":
    main()
