package com.iamahmedgamal.reader;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;

/** Synthetic ABI-state checks, NOT a dynamic phonemizer/backend or quality proof. */
final class CaireneNativeBoundaryCheck {
    private static int checks;
    private static final String manifest="a".repeat(64);
    private static final long[] token={1,18,2},stress={0,1,0};
    private static void ck(boolean b,String n){if(!b)throw new AssertionError(n);checks++;}
    static final class Stub implements CaireneNativeFrontend.Provider {
        String[] id={CaireneNativeFrontend.ABI,CairenePreparedSentence.MODEL_SHA256,
            CairenePreparedSentence.FRONTEND_SHA256,manifest};
        CaireneNativeFrontend.NativeReply reply=new CaireneNativeFrontend.NativeReply(0,token,stress,0);
        boolean closed;int called;byte[] received;boolean throwNative;
        @Override public String[] handshake(){return id;}
        @Override public CaireneNativeFrontend.NativeReply phonemize(byte[] exact){
            called++;received=exact;
            if(throwNative)throw new UnsatisfiedLinkError("synthetic missing backend");
            return reply;
        }
        @Override public void close(){closed=true;}
    }
    private static CaireneNativeFrontend prepare(Stub s){return CaireneNativeFrontend.verified(s,manifest);}
    private static void state(CaireneNativeFrontend.Result r,CaireneNativeFrontend.Status expected,String name){
        ck(r.status==expected,name);
        ck((r.packet!=null)==(expected==CaireneNativeFrontend.Status.READY),name+" packet gate");
    }
    public static void main(String[] args)throws Exception {
        File root=new File(args[0]);root.mkdirs();
        File bundle=new File(root,"bundle");bundle.mkdirs();
        String text="اختبار تجريبي؛ one.";
        state(CaireneNativeFrontend.openPrivate(root,bundle,"wrong").prepare(text),
            CaireneNativeFrontend.Status.OFFLINE_UNAVAILABLE,"manifest required");
        state(CaireneNativeFrontend.openPrivate(root,bundle,manifest).prepare(text),
            CaireneNativeFrontend.Status.OFFLINE_UNAVAILABLE,"missing manifest");
        byte[] manifestBytes="{\"lab\":\"synthetic-not-a-real-provider\"}".getBytes(StandardCharsets.UTF_8);
        Files.write(new File(bundle,"runtime-manifest.json").toPath(),manifestBytes);
        byte[] digest=MessageDigest.getInstance("SHA-256").digest(manifestBytes);
        StringBuilder hash=new StringBuilder();for(byte b:digest)hash.append(String.format(Locale.ROOT,"%02x",b&255));
        state(CaireneNativeFrontend.openPrivate(root,bundle,manifest).prepare(text),
            CaireneNativeFrontend.Status.OFFLINE_UNAVAILABLE,"manifest hash mismatch");
        state(CaireneNativeFrontend.openPrivate(root,bundle,hash.toString()).prepare(text),
            CaireneNativeFrontend.Status.OFFLINE_UNAVAILABLE,"correct manifest still missing native library");
        state(CaireneNativeFrontend.openPrivate(root,root.getParentFile(),hash.toString()).prepare(text),
            CaireneNativeFrontend.Status.OFFLINE_UNAVAILABLE,"outside private root");
        Stub wrong=new Stub();wrong.id[2]="wrong";
        try(CaireneNativeFrontend engine=prepare(wrong)){
            ck(!engine.isAvailable()&&wrong.closed,"wrong fingerprint closed");
            state(engine.prepare(text),CaireneNativeFrontend.Status.OFFLINE_UNAVAILABLE,"mismatched frontend");
        }
        wrong=new Stub();wrong.id[3]="b".repeat(64);
        ck(!prepare(wrong).isAvailable()&&wrong.closed,"wrong runtime manifest closed");
        wrong=new Stub();wrong.id[1]="wrong";
        ck(!prepare(wrong).isAvailable()&&wrong.closed,"wrong graph hash closed");
        wrong=new Stub();wrong.id[0]="wrong";
        ck(!prepare(wrong).isAvailable()&&wrong.closed,"wrong ABI closed");
        Stub stub=new Stub();
        try(CaireneNativeFrontend engine=prepare(stub)){
            ck(engine.isAvailable(),"synthetic handshake accepted");
            state(engine.prepare(""),CaireneNativeFrontend.Status.UNSUPPORTED,"blank");
            state(engine.prepare("ع".repeat(4097)),CaireneNativeFrontend.Status.UNSUPPORTED,"oversize UTF8");
            state(engine.prepare("\uD800"),CaireneNativeFrontend.Status.UNSUPPORTED,"malformed surrogate");
            ck(stub.called==0,"invalid text never reaches provider");
            CaireneNativeFrontend.Result ok=engine.prepare(text);
            state(ok,CaireneNativeFrontend.Status.READY,"synthetic valid packet only");
            ck(Arrays.equals(stub.received,text.getBytes(StandardCharsets.UTF_8)),"exact standard UTF8 delivered");
            ck(Arrays.equals(ok.packet.tokens(),token),"synthetic token mapping");
            stub.reply=new CaireneNativeFrontend.NativeReply(1,null,null,1);
            state(engine.prepare(text),CaireneNativeFrontend.Status.UNSUPPORTED,"explicit unsupported");
            stub.reply=new CaireneNativeFrontend.NativeReply(0,token,stress,1);
            state(engine.prepare(text),CaireneNativeFrontend.Status.UNSUPPORTED,"unknown source");
            stub.reply=new CaireneNativeFrontend.NativeReply(2,null,null,0);
            state(engine.prepare(text),CaireneNativeFrontend.Status.OFFLINE_UNAVAILABLE,"offline backend");
            stub.reply=new CaireneNativeFrontend.NativeReply(3,null,null,0);
            state(engine.prepare(text),CaireneNativeFrontend.Status.FAILED,"explicit failed");
            stub.reply=new CaireneNativeFrontend.NativeReply(0,new long[]{1,4,2},stress,0);
            state(engine.prepare(text),CaireneNativeFrontend.Status.FAILED,"unknown token rejected");
            stub.reply=new CaireneNativeFrontend.NativeReply(0,token,new long[]{0},0);
            state(engine.prepare(text),CaireneNativeFrontend.Status.FAILED,"malformed arrays rejected");
            stub.reply=new CaireneNativeFrontend.NativeReply(0,token,stress,-1);
            state(engine.prepare(text),CaireneNativeFrontend.Status.FAILED,"invalid unknown count");
            stub.reply=null;
            state(engine.prepare(text),CaireneNativeFrontend.Status.FAILED,"missing result");
            stub.throwNative=true;
            state(engine.prepare(text),CaireneNativeFrontend.Status.OFFLINE_UNAVAILABLE,"missing linkage");
            engine.close();
            ck(stub.closed&&!engine.isAvailable(),"closed");
            state(engine.prepare(text),CaireneNativeFrontend.Status.OFFLINE_UNAVAILABLE,"closed state");
        }
        System.out.println("ALL PASS ("+checks+" synthetic native-boundary state and validation checks)");
    }
}
