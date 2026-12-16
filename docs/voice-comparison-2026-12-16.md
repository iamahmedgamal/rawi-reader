# Voice comparison, 16 December 2026

Same Arabic paragraph for every voice: 40 words of book prose (not advertising copy).

> في صباح هادئ، جلس الكاتب إلى مكتبه القديم يقرأ صفحات لم يقرأها من سنوات. كانت الكلمات تصل
> إليه بصوت خافت، كأنها تعود من مكان بعيد. وحين انتهى، أدرك أن بعض الكتب لا تُقرأ مرة واحدة،
> بل تعود إليك كلما تغيّرت.

Measured with ffprobe (duration), a 40 ms autocorrelation F0 tracker over 16 kHz mono audio
(pitch median and the p10-p90 spread as a share of the median), and ffmpeg silencedetect at
-35 dB with a 0.25 s minimum (pause count, total, longest).

| voice | rhythm | duration | words/min | F0 median | F0 spread | pauses | pause total | longest |
|---|---|---|---|---|---|---|---|---|
| Shakir (ar-EG) | as-is | 19.3 s | 124 | 115 Hz | 85% | 7 | 5.1 s | 1.08 s |
| Shakir | -8% | 21.0 s | 114 | 115 Hz | 86% | 8 | 5.8 s | 1.18 s |
| Shakir | -15% | 22.7 s | 106 | 113 Hz | 87% | 8 | 6.3 s | 1.27 s |
| Hamed (ar-SA) | as-is | 21.7 s | 111 | 117 Hz | 108% | 7 | 4.2 s | 1.00 s |
| Hamed | -8% | 23.6 s | 102 | 117 Hz | 99% | 8 | 4.8 s | 1.09 s |
| Salma (ar-EG) | as-is | 22.7 s | 106 | 213 Hz | 51% | 8 | 5.2 s | 1.18 s |
| Salma | -8% | 24.6 s | 97 | 213 Hz | 50% | 8 | 5.6 s | 1.29 s |

## What the numbers say

Shakir at -8% reads at 114 words per minute, close to a person reading a book aloud
(110-130), and takes eight pauses totalling 5.8 s with a longest of 1.18 s. Faster than that
sounds hurried; -15% starts to drag. Hamed carries the widest pitch spread (99-108% of the
median) and the clearest MSA, which suits religious and historical books. Salma is the
narrowest (about 50%), which reads as calm rather than flat.

## Only three of the app's profiles are real voices

Shakir, Salma and Hamed are Microsoft neural voices. The other profiles in `VOICE_PROFILES`
("راجل كبير", "صوت هادي", "راجل", "شاب", "طفل ولد", "طفلة بنت") carry no `edgeVoiceId`: they
are the device voice with a pitch and rate multiplier, which is the flat voice the reader
rejected, reskinned. `pitched-oldman-demo.mp3` in this folder's companion set is Shakir shifted
to the "old man" pitch factor (0.75), which shows the artefact such a shift leaves.

## Speaking styles are not available on the free endpoint

Requesting `mstts:express-as` with style `calm`, `sad` or `narration-professional` on
`ar-EG-ShakirNeural` returned zero bytes of audio for all three, while the same request without
the element returns audio. Expressiveness on the free path comes only from rate and pause
shaping, as measured above.
