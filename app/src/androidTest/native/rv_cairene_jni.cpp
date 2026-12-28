// Research-only JNI glue. Links only when a real independently verified rv_cairene_backend
// implementation is supplied; there are no fake engine stubs or default Android build hook.
#include "rv_cairene_backend.h"
#include <jni.h>
#include <cstdint>
#include <cstring>

static rv_cairene_context *ctx(jlong handle) {
    return reinterpret_cast<rv_cairene_context *>(static_cast<intptr_t>(handle));
}
static bool terminated_ascii(const char *s,size_t limit) {
    const void *end=memchr(s,0,limit);
    if(!end)return false;
    for(size_t i=0;s+i<static_cast<const char *>(end);++i)
        if(static_cast<unsigned char>(s[i])>127)return false;
    return true;
}
extern "C" JNIEXPORT jlong JNICALL
Java_com_iamahmedgamal_reader_CaireneNativeFrontend_00024JniProvider_nativeOpen(
        JNIEnv *e,jclass,jstring path,jstring sha) {
    if(!path||!sha)return 0;
    const char *p=e->GetStringUTFChars(path,nullptr);
    if(!p)return 0;
    const char *s=e->GetStringUTFChars(sha,nullptr);
    if(!s){e->ReleaseStringUTFChars(path,p);return 0;}
    rv_cairene_context *opened=rv_cairene_open(p,s);
    e->ReleaseStringUTFChars(sha,s);e->ReleaseStringUTFChars(path,p);
    return static_cast<jlong>(reinterpret_cast<intptr_t>(opened));
}
extern "C" JNIEXPORT jobjectArray JNICALL
Java_com_iamahmedgamal_reader_CaireneNativeFrontend_00024JniProvider_nativeHandshake(
        JNIEnv *e,jclass,jlong handle) {
    if(!handle)return nullptr;
    rv_cairene_identity i{};
    if(rv_cairene_identity_get(ctx(handle),&i)!=RV_CAIR_READY)return nullptr;
    if(!terminated_ascii(i.abi,sizeof i.abi)||
       !terminated_ascii(i.model_sha256,sizeof i.model_sha256)||
       !terminated_ascii(i.frontend_identity_sha256,sizeof i.frontend_identity_sha256)||
       !terminated_ascii(i.runtime_manifest_sha256,sizeof i.runtime_manifest_sha256))return nullptr;
    jclass cls=e->FindClass("java/lang/String");
    if(!cls)return nullptr;
    jobjectArray out=e->NewObjectArray(4,cls,nullptr);
    if(!out)return nullptr;
    const char *values[]={i.abi,i.model_sha256,i.frontend_identity_sha256,i.runtime_manifest_sha256};
    for(jsize n=0;n<4;++n){
        jstring value=e->NewStringUTF(values[n]); // all strings are verified ASCII
        if(!value)return nullptr;
        e->SetObjectArrayElement(out,n,value);e->DeleteLocalRef(value);
        if(e->ExceptionCheck())return nullptr;
    }
    return out;
}
extern "C" JNIEXPORT jobject JNICALL
Java_com_iamahmedgamal_reader_CaireneNativeFrontend_00024JniProvider_nativePhonemize(
        JNIEnv *e,jclass,jlong handle,jbyteArray input) {
    if(!handle||!input)return nullptr;
    jsize length=e->GetArrayLength(input);
    if(length<1||length>RV_CAI_RENE_MAX_UTF8)return nullptr;
    uint8_t utf8[RV_CAI_RENE_MAX_UTF8];
    e->GetByteArrayRegion(input,0,length,reinterpret_cast<jbyte *>(utf8));
    if(e->ExceptionCheck())return nullptr;
    // Java passed strict UTF-8 bytes, not JNI modified UTF-8 or per-character fragments.
    rv_cairene_result result{};
    rv_cairene_status rc=rv_cairene_phonemize(ctx(handle),utf8,static_cast<size_t>(length),&result);
    if(rc!=result.status||rc<RV_CAIR_READY||rc>RV_CAIR_FAILED||
       result.count>RV_CAI_RENE_MAX_TOKENS||(rc==RV_CAIR_READY&&result.count<3))return nullptr;
    jsize n=rc==RV_CAIR_READY?result.count:0;
    jlong ids[RV_CAI_RENE_MAX_TOKENS],stress[RV_CAI_RENE_MAX_TOKENS];
    for(jsize i=0;i<n;++i){ids[i]=result.tokens[i];stress[i]=result.stress[i];}
    jlongArray a=e->NewLongArray(n),b=e->NewLongArray(n);
    if(!a||!b)return nullptr;
    if(n){e->SetLongArrayRegion(a,0,n,ids);e->SetLongArrayRegion(b,0,n,stress);}
    if(e->ExceptionCheck())return nullptr;
    jclass cls=e->FindClass("com/iamahmedgamal/reader/CaireneNativeFrontend$NativeReply");
    if(!cls)return nullptr;
    jmethodID ctor=e->GetMethodID(cls,"<init>","(I[J[JI)V");
    if(!ctor)return nullptr;
    return e->NewObject(cls,ctor,static_cast<jint>(rc),a,b,static_cast<jint>(result.unknown_count));
}
extern "C" JNIEXPORT void JNICALL
Java_com_iamahmedgamal_reader_CaireneNativeFrontend_00024JniProvider_nativeClose(
        JNIEnv *,jclass,jlong handle) {
    if(handle)rv_cairene_close(ctx(handle));
}
