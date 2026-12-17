# SilenceCut – Remove silence from recordings

Offline Android app (Kotlin, Jetpack Compose, Material 3) that removes the pauses from long lectures, meetings and voice notes. No server, no FFmpeg: decoding, analysis and encoding use the platform's MediaExtractor / MediaCodec / MediaMuxer.

## Structure
```
com.maximasoft.silencecut
├─ core/audio/     SilenceRemoverEngine + decoder/ (AudioDecoder, MediaCodecDecoder)
│                  analysis/ (RmsAnalyzer, SilenceDetector) encoder/ (AudioEncoder, AacM4aEncoder)
├─ core/ads/       AdMob + UMP consent
├─ data/           Room history, MediaStore/FileProvider file repository
├─ domain/         models, repository interfaces, use cases
├─ service/        ProcessingService (foreground, progress notification) + ProcessingController (StateFlow)
└─ ui/             home / process / result screens (MVVM), theme, navigation
```

## Engine
Two streaming passes, flat memory whatever the length:
1. decode → 10 ms RMS envelope (dBFS) → `SilenceDetector` builds the list of kept segments
   (threshold, min silence, word padding, short-blip bridging, optional noise-floor threshold);
2. decode again → only kept frames, 6 ms fades at every joint → AAC-LC .m4a.

Unit tests: `./gradlew :app:testDebugUnitTest`. Strings: `python tools/strings.py`.
Privacy policy: https://erhancppur-oss.github.io/SilenceCut/privacy.html
