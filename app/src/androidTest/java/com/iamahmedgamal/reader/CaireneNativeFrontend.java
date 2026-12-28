package com.iamahmedgamal.reader;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;

/**
 * Isolated research-only ABI boundary for an exact Cairene backend. This deliberately does not
 * ship or implement the custom native G2P. No API/phone TTS/legacy phonemizer fallback is allowed.
 * Run on a bounded worker, never UI thread; closing a native process is not cancellation.
 */
public final class CaireneNativeFrontend implements AutoCloseable {
    public enum Status { READY, OFFLINE_UNAVAILABLE, UNSUPPORTED, FAILED }
    public static final String ABI = "rv-cairene-abi-1";
    private static final long MAX_MANIFEST_BYTES = 1024L * 1024L;
    public static final class Result {
        public final Status status;public final CairenePreparedSentence packet;public final String reason;
        private Result(Status status,CairenePreparedSentence packet,String reason){
            this.status=status;this.packet=packet;this.reason=reason;
        }
    }

    /** Native backend replies: 0=processed, 1=unsupported input, 2=offline unavailable, 3=failed. */
    static final class NativeReply {
        final int code,unknownCount;final long[] tokens,stress;
        NativeReply(int code,long[] tokens,long[] stress,int unknownCount){
            this.code=code;this.tokens=tokens;this.stress=stress;this.unknownCount=unknownCount;
        }
    }
    interface Provider extends AutoCloseable {
        // ABI, exact model SHA, frontend identity SHA, verified runtime manifest SHA.
        String[] handshake();
        NativeReply phonemize(byte[] exactUtf8);
        void close();
    }
    private Provider provider;
    private final String initialReason;
    private CaireneNativeFrontend(Provider p,String reason){provider=p;initialReason=reason;}
    public synchronized boolean isAvailable(){return provider!=null;}

    /**
     * Open ONLY a pre-verified private lab bundle. The fixed installed library is never loaded
     * from paths supplied by the caller. No library is currently packaged, so ordinary state is
     * OFFLINE_UNAVAILABLE; a native handshake alone is not evidence of dynamic G2P parity.
     */
    public static CaireneNativeFrontend openPrivate(File privateFiles,File bundle,String expectedManifestSha) {
        if(!validHash(expectedManifestSha))return missing("verified-runtime-manifest-required");
        try {
            File root=privateFiles.getCanonicalFile(),asset=bundle.getCanonicalFile();
            if(!asset.isDirectory()||!asset.getPath().startsWith(root.getPath()+File.separator))
                return missing("private-asset-bundle-unavailable");
            File manifest=new File(asset,"runtime-manifest.json").getCanonicalFile();
            if(!manifest.getPath().startsWith(asset.getPath()+File.separator)||
                    !manifest.isFile()||manifest.length()<1||manifest.length()>MAX_MANIFEST_BYTES||
                    !expectedManifestSha.equals(hash(manifest)))
                return missing("runtime-manifest-mismatch");
            // Native code must additionally validate each manifest-listed asset before accepting open.
            Provider nativeProvider=JniProvider.open(asset,expectedManifestSha);
            return verified(nativeProvider,expectedManifestSha);
        } catch(LinkageError e) {return missing("native-library-unavailable");}
        catch(Exception e) {return missing("native-runtime-unavailable");}
    }

    /** Package-private for synthetic boundary tests only; real isolated-device proof uses JNI open. */
    static CaireneNativeFrontend verified(Provider p,String expectedManifestSha){
        if(p==null)return missing("native-provider-unavailable");
        try {
            String[] h=p.handshake();
            if(validHash(expectedManifestSha)&&h!=null&&h.length==4&&ABI.equals(h[0])&&
                    CairenePreparedSentence.MODEL_SHA256.equals(h[1])&&
                    CairenePreparedSentence.FRONTEND_SHA256.equals(h[2])&&
                    expectedManifestSha.equals(h[3]))
                return new CaireneNativeFrontend(p,"");
        } catch(LinkageError|RuntimeException ignored) { }
        try{p.close();}catch(LinkageError|RuntimeException ignored){}
        return missing("native-handshake-mismatch");
    }
    private static CaireneNativeFrontend missing(String reason){return new CaireneNativeFrontend(null,reason);}
    private static boolean validHash(String s){return s!=null&&s.matches("[0-9a-f]{64}");}

    /** One exact sentence, AUTO addressee only until passage-context cache identity is versioned. */
    public synchronized Result prepare(String exactText){
        if(provider==null)return result(Status.OFFLINE_UNAVAILABLE,initialReason.isEmpty()?"native-provider-closed":initialReason);
        final byte[] bytes;
        try {
            if(exactText==null||exactText.trim().isEmpty()||exactText.length()>CairenePreparedSentence.MAX_TEXT_UTF8)
                return result(Status.UNSUPPORTED,"bounded-text-required");
            ByteBuffer b=StandardCharsets.UTF_8.newEncoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).encode(CharBuffer.wrap(exactText));
            if(b.remaining()>CairenePreparedSentence.MAX_TEXT_UTF8)return result(Status.UNSUPPORTED,"bounded-text-required");
            bytes=new byte[b.remaining()];b.get(bytes);
        } catch(Exception e) {return result(Status.UNSUPPORTED,"invalid-unicode");}
        try {
            NativeReply r=provider.phonemize(bytes);
            if(r==null||r.unknownCount<0)return result(Status.FAILED,"invalid-native-result");
            if(r.code==1||r.unknownCount>0)return result(Status.UNSUPPORTED,"frontend-unsupported");
            if(r.code==2)return result(Status.OFFLINE_UNAVAILABLE,"native-assets-unavailable");
            if(r.code!=0)return result(Status.FAILED,"frontend-runtime-failure");
            CairenePreparedSentence p=CairenePreparedSentence.fromFrontend(
                    exactText,CairenePreparedSentence.FRONTEND_SHA256,r.tokens,r.stress,0);
            return new Result(Status.READY,p,"");
        } catch(LinkageError e) {return result(Status.OFFLINE_UNAVAILABLE,"native-linkage-unavailable");}
        catch(RuntimeException e) {return result(Status.FAILED,"native-result-invalid");}
    }
    private static Result result(Status s,String why){return new Result(s,null,why);}
    @Override public synchronized void close(){
        Provider p=provider;provider=null;
        if(p!=null)try{p.close();}catch(LinkageError|RuntimeException ignored){}
    }
    private static String hash(File f)throws Exception{
        MessageDigest sha=MessageDigest.getInstance("SHA-256");
        long total=0;
        try(InputStream in=new FileInputStream(f)){
            byte[] bytes=new byte[8192];int n;
            while((n=in.read(bytes))!=-1){
                total+=n;if(total>MAX_MANIFEST_BYTES)throw new IOException("Manifest exceeds bound");
                sha.update(bytes,0,n);
            }
        }
        StringBuilder s=new StringBuilder();for(byte b:sha.digest())s.append(String.format(Locale.ROOT,"%02x",b&255));
        return s.toString();
    }

    /**
     * Fixed JNI ABI. No rv-cairene library is present in this branch. The implementation must
     * call exact context-aware arz+dizione G2P with original UTF-8; returning hard-coded vectors
     * is not a valid implementation or native acceptance.
     */
    private static final class JniProvider implements Provider {
        private long handle;
        private JniProvider(long handle){this.handle=handle;}
        static Provider open(File bundle,String expectedManifestSha) {
            System.loadLibrary("readvox_cairene_abi1");
            long h=nativeOpen(bundle.getPath(),expectedManifestSha);
            return h==0?null:new JniProvider(h);
        }
        @Override public String[] handshake(){return nativeHandshake(handle);}
        @Override public NativeReply phonemize(byte[] bytes){return nativePhonemize(handle,bytes);}
        @Override public void close(){if(handle!=0){long h=handle;handle=0;nativeClose(h);}}
        private static native long nativeOpen(String privateBundlePath,String expectedManifestSha);
        private static native String[] nativeHandshake(long handle);
        private static native NativeReply nativePhonemize(long handle,byte[] exactUtf8);
        private static native void nativeClose(long handle);
    }
}
