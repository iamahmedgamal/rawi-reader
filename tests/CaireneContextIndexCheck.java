import com.iamahmedgamal.reader.CaireneContextIndex;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;

final class CaireneContextIndexCheck {
    private static int checks;
    interface Work {void run()throws Exception;}
    private static void ck(boolean value,String msg){if(!value)throw new AssertionError(msg);checks++;}
    private static void rejects(Work w,String msg)throws Exception{
        try{w.run();}catch(IOException expected){checks++;return;}
        throw new AssertionError(msg);
    }
    private static String dec(String v){return new String(Base64.getDecoder().decode(v),StandardCharsets.UTF_8);}
    private static String hex(byte[] b){StringBuilder s=new StringBuilder();for(byte x:b)s.append(String.format(Locale.ROOT,"%02x",x&255));return s.toString();}
    private static byte[] unhex(String s){byte[] b=new byte[32];for(int i=0;i<32;i++)b[i]=(byte)Integer.parseInt(s.substring(2*i,2*i+2),16);return b;}
    private static String hash(Path p)throws Exception{return hex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(p)));}
    private static Path synthetic(Path p,String runtime,String cache,boolean malformed)throws Exception{
        byte[] key="كتاب".getBytes(StandardCharsets.UTF_8);
        byte[] reading="kitaab\tsynthetic:only".getBytes(StandardCharsets.UTF_8);
        int len=9+key.length+reading.length;
        try(DataOutputStream out=new DataOutputStream(Files.newOutputStream(p,StandardOpenOption.CREATE_NEW))){
            out.write("RVCTX001".getBytes(StandardCharsets.US_ASCII));out.write(unhex(runtime));out.write(unhex(cache));
            out.writeInt(1);out.writeLong(92);out.writeInt(0);out.writeInt(len);
            out.writeShort(key.length);out.writeShort(malformed?8192:32);
            out.writeByte(4);out.writeInt(reading.length);out.write(key);out.write(reading);
        }
        return p;
    }
    public static void main(String[] args)throws Exception{
        if(args.length!=7)throw new IllegalArgumentException("index fileSha runtimeSha cacheSha privateSamples count temp");
        File f=new File(args[0]);String indexSha=args[1],runtime=args[2],cache=args[3];
        int rows=0,prefixCases=0;long t=System.nanoTime();
        try(CaireneContextIndex index=CaireneContextIndex.open(f,indexSha,runtime,cache)){
            long opened=System.nanoTime();
            ck(index.size()==Integer.parseInt(args[5]),"full record count");
            for(String row:Files.readAllLines(Paths.get(args[4]),StandardCharsets.UTF_8)){
                String[] x=row.split("\\t",-1);
                ck(x.length==6,"private sample shape");
                String key=dec(x[0]);
                CaireneContextIndex.Entry e=index.lookup(key);
                ck(e.present==x[1].equals("1"),"exact presence");
                ck(e.rawTag==Integer.parseInt(x[2]),"raw tag");
                ck(index.tag(key)==Integer.parseInt(x[3]),"upstream fallback tag");
                ck(e.flags==Integer.parseInt(x[4]),"all context set memberships");
                ck(e.readings.equals(dec(x[5])),"exact readings and ordering");
                if(!x[2].equals(x[3]))prefixCases++;
                rows++;
            }
            long ended=System.nanoTime();
            ck(rows>=1000&&prefixCases>=100,"broad actual source checks");
            ck(!index.lookup("ع".repeat(4096)).present,"bounded oversized key");
            rejects(()->index.lookup("\uD800"),"malformed key");
            System.out.printf(Locale.ROOT,"Actual context lookups %d, prefix fallbacks %d, open %.3fms, queries %.3fms%n",
                rows,prefixCases,(opened-t)/1e6,(ended-opened)/1e6);
            index.close();
            rejects(()->index.lookup("كتاب"),"closed index");
        }
        String wrong="0".repeat(64);
        rejects(()->CaireneContextIndex.open(f,wrong,runtime,cache),"wrong file SHA");
        rejects(()->CaireneContextIndex.open(f,indexSha,wrong,cache),"wrong runtime SHA");
        rejects(()->CaireneContextIndex.open(f,indexSha,runtime,wrong),"wrong cache SHA");
        Path tmp=Paths.get(args[6]);Files.createDirectories(tmp);
        Path valid=synthetic(tmp.resolve("valid.rvctx"),runtime,cache,false);
        try(CaireneContextIndex small=CaireneContextIndex.open(valid.toFile(),hash(valid),runtime,cache)){
            CaireneContextIndex.Entry e=small.lookup("كتاب");
            ck(e.present&&e.rawTag==32&&e.has(CaireneContextIndex.AMBIGUOUS)&&e.readings.equals("kitaab\tsynthetic:only"),
                "synthetic exact record");
            ck(small.tag("وكتاب")==32,"synthetic prefix fallback");
            ck(!small.lookup("وكتاب").present,"raw membership never guessed");
        }
        Path malformed=synthetic(tmp.resolve("bad.rvctx"),runtime,cache,true);
        try(CaireneContextIndex bad=CaireneContextIndex.open(malformed.toFile(),hash(malformed),runtime,cache)){
            rejects(()->bad.lookup("كتاب"),"malformed metadata even with matching file hash");
        }
        System.out.printf("ALL PASS (%d checks; actual source rows %d)%n",checks,rows);
    }
}
