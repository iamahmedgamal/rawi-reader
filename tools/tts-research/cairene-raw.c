// Research-only raw eSpeak IPA seam. This is not the semantic Cairene frontend.
#include <espeak-ng/speak_lib.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#define INPUT_MAX 8192
#define OUTPUT_MAX 65536
// Global eSpeak engine: one caller at a time; data_root contains espeak-ng-data.
int rv_raw_start(const char *data_root) {
    if (!data_root || !*data_root) return -1;
    if (espeak_Initialize(AUDIO_OUTPUT_SYNCHRONOUS, 0, data_root, espeakINITIALIZE_DONT_EXIT) <= 0) return -2;
    if (espeak_SetVoiceByName("arz") != EE_OK) { espeak_Terminate(); return -3; }
    return 0;
}
int rv_raw_stop(void) { return espeak_Terminate() == EE_OK ? 0 : -1; }
int rv_raw_ipa(const unsigned char *text, size_t n, char *out, size_t cap) {
    if (!text || !out || cap < 1 || cap > OUTPUT_MAX || !n || n > INPUT_MAX ||
        memchr(text, 0, n) || memchr(text, '\n', n) || memchr(text, '\r', n)) return -1;
    char input[INPUT_MAX + 1]; memcpy(input, text, n); input[n] = 0;
    const void *ptr = input; size_t used = 0, steps = 0; out[0] = 0;
    while (ptr) {
        const void *prev = ptr;
        const char *phones = espeak_TextToPhonemes(&ptr, espeakCHARS_UTF8 | espeakPHONEMES, espeakPHONEMES_IPA);
        if (!phones || (ptr && (const char*)ptr <= (const char*)prev) || ++steps > n + 1) return -2;
        size_t len = strlen(phones);
        if (!len) continue;
        if (len + (used ? 1 : 0) >= cap - used) return -3;
        if (used) out[used++] = ' ';
        memcpy(out + used, phones, len); used += len; out[used] = 0;
    }
    return (int)used;
}
#ifdef RV_RAW_PROBE
int main(int argc, char **argv) {
    char out[OUTPUT_MAX], text[INPUT_MAX + 2];
    if (argc != 2 || rv_raw_start(argv[1])) return 2;
    while (fgets(text, sizeof(text), stdin)) {
        size_t n = strlen(text);
        if (!n || text[n - 1] != '\n') { rv_raw_stop(); return 3; }
        int status = rv_raw_ipa((const unsigned char *)text, n - 1, out, sizeof(out));
        if (status < 0) { rv_raw_stop(); return 4; }
        puts(out);
    }
    return rv_raw_stop() ? 5 : 0;
}
#endif
