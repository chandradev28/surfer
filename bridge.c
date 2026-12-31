#include <jni.h>
#include "tinyasr.h"
static tinyasr_models *m;
static tinyasr_session *s;
JNIEXPORT jstring JNICALL Java_org_surfer_island_Speech_begin(JNIEnv *e,jclass c,jstring model,jstring vad){
 char err[512]={0};
 if(!m){
 const char *a=(*e)->GetStringUTFChars(e,model,0),*b=(*e)->GetStringUTFChars(e,vad,0);
 m=tinyasr_load_file(a,b,err,sizeof(err));
 (*e)->ReleaseStringUTFChars(e,model,a);
 (*e)->ReleaseStringUTFChars(e,vad,b);
 if(!m)return (*e)->NewStringUTF(e,err);
 tinyasr_set_threads(m,2);
 }
 if(s)tinyasr_session_free(s);
 s=tinyasr_session_new(m,"en",NULL,2,0,err,sizeof(err));
 if(s)tinyasr_session_set_context(s,"Notes Settings WhatsApp",
   "Open Notes Tap New Note Swipe Scroll Down Type Click Search",NULL,1.5f);
 return s?NULL:(*e)->NewStringUTF(e,err);
}
JNIEXPORT jstring JNICALL Java_org_surfer_island_Speech_feed(JNIEnv *e,jclass c,jshortArray data,jint n){
 float pcm[4096];
 if(n>4096||n<0||!s)return NULL;
 const char *out;
 if(data){
 jshort *x=(*e)->GetShortArrayElements(e,data,0);
 for(int i=0;i<n;i++)pcm[i]=x[i]/32768.f;
 (*e)->ReleaseShortArrayElements(e,data,x,JNI_ABORT);
 out=tinyasr_session_push(s,pcm,n);
 }else out=tinyasr_session_finish(s);
 jstring result=(*e)->NewStringUTF(e,out?out:"[]");
 if(!data){tinyasr_session_free(s);s=NULL;}
 return result;
}
JNIEXPORT void JNICALL Java_org_surfer_island_Speech_release(JNIEnv *e,jclass c){
 if(s)tinyasr_session_free(s);s=NULL;
 if(m)tinyasr_free(m);m=NULL;
}
