package com.iamahmedgamal.reader;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;

/**
 * Private, read-only Cairene context resource. No paradigm generation on phone, no full-map heap
 * allocation, no guessed normalization. The converter extracts exact fields from the pinned
 * official Lexicon; this reader implements only indexed lookups and its exact و/ف tag fallback,
 * not gender/homograph/sandhi inference. No generated third-party resource is shipped.
 */
public final class CaireneContextIndex implements AutoCloseable {
    public static final int ADJECTIVE=1, VERB=2, AMBIGUOUS=4, SHADDA_ONLY=8,
            K_STEM=16, T_NOUN=32, T_VERB=64;
    private static final byte[] MAGIC="RVCTX001".getBytes(StandardCharsets.US_ASCII);
    private static final int HEADER=84, MAX_COUNT=1_000_000, MAX_KEY=256, MAX_READINGS=4096;
    private static final long MAX_FILE=128L*1024*1024;
    private final RandomAccessFile file;
    private final int count;
    private final long recordsBase,recordsSize;
    private boolean closed;
    public static final class Entry {
        public final boolean present;
        public final int rawTag,flags;
        /** Exact ordered raw "mnemonic<TAB>features" rows separated by LF, as in Lexicon.readings. */
        public final String readings;
        private Entry(boolean p,int t,int f,String r){present=p;rawTag=t;flags=f;readings=r;}
        public boolean has(int flag){return (flags&flag)!=0;}
    }
    private static final Entry ABSENT=new Entry(false,0,0,"");

    private CaireneContextIndex(RandomAccessFile f,int n,long base,long size){
        file=f;count=n;recordsBase=base;recordsSize=size;
    }

    /** Only accept an externally verified pinned private resource, not an arbitrary user file. */
    public static CaireneContextIndex open(File input,String expectedFileSha,
                                           String expectedRuntimeSha,String expectedCacheSha)throws IOException {
        byte[] fileSha=fromHex(expectedFileSha),runtimeSha=fromHex(expectedRuntimeSha),cacheSha=fromHex(expectedCacheSha);
        RandomAccessFile f=new RandomAccessFile(input,"r");
        boolean success=false;
        try{
            long size=f.length();
            if(size<HEADER+8L||size>MAX_FILE)throw new IOException("Context resource size outside bounds");
            MessageDigest sha=sha256();byte[] chunk=new byte[65536];int got;long total=0;
            while((got=f.read(chunk))!=-1){total+=got;if(total>MAX_FILE)throw new IOException("Context changed while reading");sha.update(chunk,0,got);}
            if(total!=size||!MessageDigest.isEqual(sha.digest(),fileSha))
                throw new IOException("Context resource hash mismatch");
            f.seek(0);
            byte[] magic=new byte[8],runtime=new byte[32],cache=new byte[32];
            f.readFully(magic);f.readFully(runtime);f.readFully(cache);
            int count=f.readInt();long base=f.readLong();
            if(!Arrays.equals(magic,MAGIC)||!MessageDigest.isEqual(runtime,runtimeSha)||
                    !MessageDigest.isEqual(cache,cacheSha))
                throw new IOException("Context format or source identity mismatch");
            if(count<1||count>MAX_COUNT||base!=HEADER+(count+1L)*4||base>=size)
                throw new IOException("Context index bounds mismatch");
            long recordSize=size-base;
            f.seek(HEADER);
            if(unsigned32(f)!=0)throw new IOException("Invalid initial index offset");
            f.seek(HEADER+count*4L);
            if(unsigned32(f)!=recordSize)throw new IOException("Invalid final index offset");
            CaireneContextIndex out=new CaireneContextIndex(f,count,base,recordSize);success=true;return out;
        } finally{if(!success)f.close();}
    }
    public int size(){return count;}

    /** Raw key, under upstream spelling identity. Missing key is not a narrator failure. */
    public synchronized Entry lookup(String spelling)throws IOException{
        if(closed)throw new IOException("Context index closed");
        if(spelling==null||spelling.isEmpty()||spelling.length()>MAX_KEY)return ABSENT;
        byte[] key=encode(spelling);
        if(key.length>MAX_KEY)return ABSENT;
        int lo=0,hi=count-1;
        while(lo<=hi){
            int mid=lo+(hi-lo)/2;
            file.seek(HEADER+mid*4L);
            long start=unsigned32(file),end=unsigned32(file);
            if(start<0||end<=start||end>recordsSize||end-start<10)
                throw new IOException("Malformed context index record bounds");
            file.seek(recordsBase+start);
            int keyLen=file.readUnsignedShort(),tag=file.readUnsignedShort(),flags=file.readUnsignedByte();
            int valueLen=file.readInt();
            if(keyLen<1||keyLen>MAX_KEY||tag>8191||(flags&~127)!=0||
                    valueLen<0||valueLen>MAX_READINGS||9L+keyLen+valueLen!=end-start)
                throw new IOException("Malformed context entry");
            byte[] disk=new byte[keyLen];file.readFully(disk);
            int cmp=compare(key,disk);
            if(cmp<0){hi=mid-1;continue;}
            if(cmp>0){lo=mid+1;continue;}
            byte[] value=new byte[valueLen];file.readFully(value);
            return new Entry(true,tag,flags,decode(value));
        }
        return ABSENT;
    }

    /** Exact upstream Lexicon.tag: only when raw tag zero, و/ف prefix and >3 code points. */
    public synchronized int tag(String spelling)throws IOException{
        if(spelling==null||spelling.isEmpty())return lookup("").rawTag;
        if(spelling.length()>MAX_KEY+1)return 0;
        int m=lookup(spelling).rawTag;
        if(m==0&&(spelling.charAt(0)=='و'||spelling.charAt(0)=='ف')&&
                spelling.codePointCount(0,spelling.length())>3)
            m=lookup(spelling.substring(1)).rawTag;
        return m;
    }
    private static int compare(byte[] a,byte[] b){
        for(int i=0;i<Math.min(a.length,b.length);i++){
            int x=a[i]&255,y=b[i]&255;if(x!=y)return x<y?-1:1;
        }
        return Integer.compare(a.length,b.length);
    }
    private static long unsigned32(RandomAccessFile f)throws IOException{return ((long)f.readInt())&0xffffffffL;}
    private static byte[] encode(String text)throws IOException{
        try{
            ByteBuffer b=StandardCharsets.UTF_8.newEncoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT).encode(CharBuffer.wrap(text));
            byte[] out=new byte[b.remaining()];b.get(out);return out;
        }catch(CharacterCodingException e){throw new IOException("Invalid UTF-8 context key",e);}
    }
    private static String decode(byte[] b)throws IOException{
        try{return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(b)).toString();}
        catch(CharacterCodingException e){throw new IOException("Invalid context reading UTF-8",e);}
    }
    private static byte[] fromHex(String hex)throws IOException{
        if(hex==null||!hex.matches("[0-9a-f]{64}"))throw new IOException("Verified SHA required");
        byte[] out=new byte[32];for(int i=0;i<32;i++)out[i]=(byte)Integer.parseInt(hex.substring(i*2,i*2+2),16);return out;
    }
    private static MessageDigest sha256(){
        try{return MessageDigest.getInstance("SHA-256");}catch(NoSuchAlgorithmException e){throw new AssertionError(e);}
    }
    @Override public synchronized void close()throws IOException{
        if(!closed){closed=true;file.close();}
    }
}
