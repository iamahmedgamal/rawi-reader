import com.iamahmedgamal.reader.CaireneGoldenText;
import com.iamahmedgamal.reader.CairenePreparedSentence;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;

final class CairenePreparedCheck {
    private static int checks=0;
    private static void ck(boolean ok,String name){
        if(!ok)throw new AssertionError(name); checks++;
    }
    interface F { void run() throws Exception; }
    private static void rejects(F f,String name) throws Exception {
        try { f.run(); }
        catch(IllegalArgumentException|IOException expected){checks++;return;}
        throw new AssertionError(name);
    }
    private static long[] nums(String csv) {
        return Arrays.stream(csv.split(",")).mapToLong(Long::parseLong).toArray();
    }
    private static CairenePreparedSentence read(byte[] packet,String text)throws Exception{
        return CairenePreparedSentence.decode(new ByteArrayInputStream(packet),text);
    }
    private static byte[] resign(byte[] packet)throws Exception{
        byte[] sha=MessageDigest.getInstance("SHA-256").digest(Arrays.copyOf(packet,packet.length-32));
        System.arraycopy(sha,0,packet,packet.length-32,32);return packet;
    }
    public static void main(String[] args)throws Exception{
        if(args.length!=2)throw new IllegalArgumentException("fixture file and private output dir");
        Map<String,byte[]> contents=new HashMap<>();
        Map<String,String> keys=new HashMap<>();
        int rows=0;
        Path out=Paths.get(args[1]);Files.createDirectories(out);
        for(String line:Files.readAllLines(Paths.get(args[0]),StandardCharsets.UTF_8)){
            if(line.isEmpty())continue;
            String[] f=line.split("\\t",-1);String text=CaireneGoldenText.exact(f[0]);
            long[] ids=nums(f[2]),stress=nums(f[3]);
            CairenePreparedSentence packet=CairenePreparedSentence.fromFrontend(text,
                CairenePreparedSentence.FRONTEND_SHA256,ids,stress,0);
            byte[] bytes=packet.encode();
            CairenePreparedSentence recovered=read(bytes,text);
            ck(Arrays.equals(ids,recovered.tokens()), "actual golden token parity "+f[0]);
            ck(Arrays.equals(stress,recovered.stress()), "actual golden stress parity "+f[0]);
            ck(Arrays.equals(bytes,recovered.encode()),"deterministic packet");
            ck(bytes.length<=CairenePreparedSentence.MAX_PACKET_BYTES,"bounded size");
            ck(!new String(bytes,StandardCharsets.UTF_8).contains(text),"no raw text in packet");
            String key=CairenePreparedSentence.cacheKey(text);
            ck(key.matches("[a-f0-9]{64}"),"cache key format");
            if(contents.containsKey(f[0])){
                ck(Arrays.equals(contents.get(f[0]),bytes),"voice-independent preprocessing");
                ck(keys.get(f[0]).equals(key),"voice-independent key");
            } else {
                contents.put(f[0],bytes);keys.put(f[0],key);
                Files.write(out.resolve(f[0]+".cairene"),bytes);
            }
            rows++;
        }
        ck(rows==10 && contents.size()==5,"all actual original goldens");
        ck(new HashSet<>(keys.values()).size()==5,"distinct exact-text keys");
        String text=CaireneGoldenText.exact("egy-neutral");
        byte[] valid=contents.get("egy-neutral");
        rejects(()->read(valid,text+" "),"exact original text changed");
        rejects(()->read(valid,"محتوى مختلف"),"wrong sentence");
        rejects(()->read(Arrays.copyOf(valid,valid.length+1),text),"trailing corruption");
        rejects(()->read(Arrays.copyOf(valid,valid.length-1),text),"truncated");
        byte[] corrupt=valid.clone();corrupt[50]^=1;rejects(()->read(corrupt,text),"checksum");
        byte[] magic=valid.clone();magic[0]^=1;rejects(()->read(resign(magic),text),"wrong format version");
        byte[] model=valid.clone();model[8]^=1;rejects(()->read(resign(model),text),"wrong model revision");
        byte[] frontend=valid.clone();frontend[40]^=1;rejects(()->read(resign(frontend),text),"wrong frontend fingerprint");
        byte[] invalidCount=valid.clone();invalidCount[104]=127;rejects(()->read(resign(invalidCount),text),"inflated count");
        byte[] invalidToken=valid.clone();invalidToken[107]=4;rejects(()->read(resign(invalidToken),text),"unknown token");
        byte[] invalidStress=valid.clone();int n=((valid[104]&255)<<8)|(valid[105]&255);invalidStress[106+n+1]=3;
        rejects(()->read(resign(invalidStress),text),"invalid stress flag");
        rejects(()->read(new byte[CairenePreparedSentence.MAX_PACKET_BYTES+1],text),"oversize stream");
        long[] goodIds={1,18,2},goodStress={0,1,0};String fp=CairenePreparedSentence.FRONTEND_SHA256;
        rejects(()->CairenePreparedSentence.fromFrontend(text,"wrong",goodIds,goodStress,0),"wrong producer");
        rejects(()->CairenePreparedSentence.fromFrontend(text,fp,goodIds,goodStress,1),"unknown source material");
        rejects(()->CairenePreparedSentence.fromFrontend(text,fp,new long[]{1,4,2},goodStress,0),"unknown id");
        rejects(()->CairenePreparedSentence.fromFrontend(text,fp,new long[]{1,0,2},goodStress,0),"pad");
        rejects(()->CairenePreparedSentence.fromFrontend(text,fp,new long[]{1,1,2},goodStress,0),"interior BOS");
        rejects(()->CairenePreparedSentence.fromFrontend(text,fp,new long[]{1,2,2},goodStress,0),"interior EOS");
        rejects(()->CairenePreparedSentence.fromFrontend(text,fp,new long[]{1,84,2},goodStress,0),"unknown symbol range");
        rejects(()->CairenePreparedSentence.fromFrontend(text,fp,goodIds,new long[]{0,3,0},0),"stress range");
        rejects(()->CairenePreparedSentence.fromFrontend(text,fp,goodIds,new long[]{1,0,0},0),"BOS stress");
        rejects(()->CairenePreparedSentence.fromFrontend(text,fp,goodIds,new long[]{0,0},0),"unequal arrays");
        rejects(()->CairenePreparedSentence.fromFrontend(text,fp,new long[151],new long[151],0),"oversize tokens");
        rejects(()->CairenePreparedSentence.fromFrontend(" ",fp,goodIds,goodStress,0),"blank");
        rejects(()->CairenePreparedSentence.fromFrontend("a".repeat(8193),fp,goodIds,goodStress,0),"oversize text");
        rejects(()->CairenePreparedSentence.fromFrontend("ع".repeat(4097),fp,goodIds,goodStress,0),"oversize UTF8");
        rejects(()->CairenePreparedSentence.fromFrontend("\uD800",fp,goodIds,goodStress,0),"malformed Unicode");
        CairenePreparedSentence immutable=CairenePreparedSentence.fromFrontend(text,fp,goodIds,goodStress,0);
        goodIds[1]=4;immutable.tokens()[1]=4;immutable.stress()[1]=3;
        ck(immutable.tokens()[1]==18&&immutable.stress()[1]==1,"immutable defensive copy");
        System.out.println("ALL PASS ("+checks+" checks; 10 exact golden rows; 5 version-bound packets)");
    }
}
