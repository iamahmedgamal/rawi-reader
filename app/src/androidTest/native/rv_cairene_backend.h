/*
 * ReadVox private Cairene research backend ABI. Integration scaffold only; no implementation,
 * model, espeak source, dynamic library or runtime is distributed here.
 *
 * Implement using the independently verified exact official arz/dizione pipeline. No system TTS,
 * network access, guessed phonemes, hardcoded test vectors or substituted old MSA engine.
 */
#ifndef RV_CAI_RENE_BACKEND_H
#define RV_CAI_RENE_BACKEND_H
#include <stddef.h>
#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

#define RV_CAI_RENE_ABI "rv-cairene-abi-1"
#define RV_CAI_RENE_MAX_UTF8 8192u
#define RV_CAI_RENE_MAX_TOKENS 150u

typedef struct rv_cairene_context rv_cairene_context;
typedef enum {
    RV_CAIR_READY=0, RV_CAIR_UNSUPPORTED=1, RV_CAIR_OFFLINE_UNAVAILABLE=2, RV_CAIR_FAILED=3
} rv_cairene_status;
typedef struct {
    rv_cairene_status status;
    uint16_t count;
    uint16_t unknown_count;
    uint8_t tokens[RV_CAI_RENE_MAX_TOKENS];
    uint8_t stress[RV_CAI_RENE_MAX_TOKENS];
} rv_cairene_result;
typedef struct {
    /* All NUL-terminated ASCII, validated by bridge; no private input text or personal data. */
    char abi[32];
    char model_sha256[65];
    char frontend_identity_sha256[65];
    char runtime_manifest_sha256[65];
} rv_cairene_identity;

/* Verify the complete pinned manifest AND each asset's size/hash before returning a context.
 * A custom compiled arz dictionary, semantic context front-end and dizione data are all mandatory.
 * Never use external paths, network or a downloaded executable at runtime. */
rv_cairene_context *rv_cairene_open(const char *private_bundle_utf8,const char *expected_manifest_sha256);
rv_cairene_status rv_cairene_identity_get(rv_cairene_context *,rv_cairene_identity *);
/* Call exactly one whole sentence, not independent words; preserve shared gender/context.
 * AUTO addressee only. The implementation must write a bounded result; UNKNOWN/suppressed
 * material must fail closed or return unsupported, never count a partial read as success. */
rv_cairene_status rv_cairene_phonemize(rv_cairene_context *,const uint8_t *utf8,size_t byte_count,rv_cairene_result *out);
void rv_cairene_close(rv_cairene_context *);

#ifdef __cplusplus
}
#endif
#endif
