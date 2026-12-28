// Research-only JNI adapter for the patched exact raw eSpeak API.
#include <jni.h>
#include <pthread.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>
#include <limits.h>
int rv_raw_start(const char *data_root);
int rv_raw_stop(void);
int rv_raw_ipa(const unsigned char *text, size_t n, char *out, size_t cap);
static pthread_mutex_t mutex=PTHREAD_MUTEX_INITIALIZER;
static jlong active=0, counter=0;
static void fail(JNIEnv *env,const char *message){
    jclass cls=(*env)->FindClass(env,"java/io/IOException");
    if(cls) (*env)->ThrowNew(env,cls,message);
}
JNIEXPORT jlong JNICALL Java_com_iamahmedgamal_reader_CaireneRawJni_nativeOpen(JNIEnv *env,jclass cls,jbyteArray path){
    (void)cls;
    if(!path){fail(env,"Missing data root");return 0;}
    jsize n=(*env)->GetArrayLength(env,path); if(n<1||n>4095){fail(env,"Data root outside bounds");return 0;}
    char root[4096];(*env)->GetByteArrayRegion(env,path,0,n,(jbyte*)root);
    if((*env)->ExceptionCheck(env))return 0;
    if(memchr(root,0,n)){fail(env,"Data root contains NUL");return 0;}root[n]=0;
    pthread_mutex_lock(&mutex);
    if(active||counter==INT64_MAX){pthread_mutex_unlock(&mutex);fail(env,"Raw engine already active or exhausted");return 0;}
    int status=rv_raw_start(root);
    if(status){pthread_mutex_unlock(&mutex);fail(env,"Cannot initialize pinned ARM raw engine");return 0;}
    active=++counter;jlong handle=active;pthread_mutex_unlock(&mutex);return handle;
}
JNIEXPORT jbyteArray JNICALL Java_com_iamahmedgamal_reader_CaireneRawJni_nativeIpa(JNIEnv *env,jclass cls,jlong handle,jbyteArray data){
    (void)cls;
    if(!data){fail(env,"Missing normalized record");return NULL;}
    jsize n=(*env)->GetArrayLength(env,data);if(n<=0||n>8192){fail(env,"Normalized record outside bounds");return NULL;}
    unsigned char input[8192];(*env)->GetByteArrayRegion(env,data,0,n,(jbyte*)input);
    if((*env)->ExceptionCheck(env))return NULL;
    char *out=malloc(65536);if(!out){fail(env,"Memory unavailable");return NULL;}
    pthread_mutex_lock(&mutex);
    if(!active||active!=handle){pthread_mutex_unlock(&mutex);free(out);fail(env,"Raw engine session closed or stale");return NULL;}
    int count=rv_raw_ipa(input,(size_t)n,out,65536);
    pthread_mutex_unlock(&mutex);
    if(count<0){free(out);fail(env,"Raw phoneme input rejected");return NULL;}
    jbyteArray result=(*env)->NewByteArray(env,count);
    if(result&&count)(*env)->SetByteArrayRegion(env,result,0,count,(const jbyte*)out);
    free(out);return result;
}
JNIEXPORT void JNICALL Java_com_iamahmedgamal_reader_CaireneRawJni_nativeClose(JNIEnv *env,jclass cls,jlong handle){
    (void)cls;pthread_mutex_lock(&mutex);
    if(!active||active!=handle){pthread_mutex_unlock(&mutex);return;}
    int status=rv_raw_stop();active=0;pthread_mutex_unlock(&mutex);
    if(status)fail(env,"Raw engine could not terminate cleanly");
}
