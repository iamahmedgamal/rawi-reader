package com.iamahmedgamal.reader;
import java.io.*;
import java.nio.*;
import java.nio.charset.*;
import java.security.*;
import java.util.*;
/** Private raw IPA JNI session, not full Cairene preprocessing. */
public final class CaireneRawJni implements AutoCloseable {
    private static final Charset UTF8=StandardCharsets.UTF_8;
    private static final long MAX_FILE=64L*1024*1024, MAX_TOTAL=128L*1024*1024;
    static { System.loadLibrary("cairene_raw_jni"); }
    private long handle;
    private CaireneRawJni(long handle){this.handle=handle;}
    private static native long nativeOpen(byte[] root)throws IOException;
    private static native byte[] nativeIpa(long handle,byte[] text)throws IOException;
    private static native void nativeClose(long handle)throws IOException;
    static byte[] encode(String s)throws IOException{
        try{ByteBuffer b=UTF8.newEncoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).encode(CharBuffer.wrap(s));
            byte[] bytes=new byte[b.remaining()];b.get(bytes);return bytes;}
        catch(CharacterCodingException e){throw new IOException("Invalid UTF-8 input",e);}
    }
    static String decode(byte[] bytes)throws IOException{
        try{return UTF8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();}
        catch(CharacterCodingException e){throw new IOException("Invalid raw output",e);}
    }
    static String sha(File file,long max)throws IOException{
        if(!file.isFile()||file.length()>max)throw new IOException("Private resource size outside bounds");
        try(InputStream in=new FileInputStream(file)){
            MessageDigest m=MessageDigest.getInstance("SHA-256");byte[] b=new byte[65536];long total=0;int n;
            while((n=in.read(b))!=-1){total+=n;if(total>max)throw new IOException("Private resource too large");m.update(b,0,n);}
            StringBuilder out=new StringBuilder(64);for(byte x:m.digest())out.append(String.format(Locale.ROOT,"%02x",x&255));return out.toString();
        }catch(NoSuchAlgorithmException impossible){throw new AssertionError(impossible);}
    }
    static void verify(File dataRoot,File manifest,String expectedSha)throws IOException{
        if(expectedSha==null||!expectedSha.matches("[a-f0-9]{64}")||!sha(manifest,128*1024).equals(expectedSha))
            throw new IOException("Private resource manifest mismatch");
        File data=new File(dataRoot,"espeak-ng-data").getCanonicalFile();
        if(!data.isDirectory()||!data.equals(new File(dataRoot.getCanonicalFile(),"espeak-ng-data")))throw new IOException("Private data root invalid");
        Set<String> paths=new HashSet<>();long total=0;
        try(BufferedReader r=new BufferedReader(new InputStreamReader(new FileInputStream(manifest),UTF8))){
            String line;while((line=r.readLine())!=null){
                String[] parts=line.split("\t",-1);
                if(parts.length!=2||!parts[0].matches("[a-f0-9]{64}")||!parts[1].matches("[A-Za-z0-9_!./+ -]{1,128}"))
                    throw new IOException("Malformed private manifest");
                String name=parts[1];
                if(name.startsWith("/")||Arrays.asList(name.split("/",-1)).contains("..")||!paths.add(name)||paths.size()>1024)
                    throw new IOException("Unsafe or duplicate private resource path");
                File f=new File(data,name);
                if(!f.getCanonicalFile().equals(f.getAbsoluteFile())||!f.isFile()||f.length()>MAX_FILE)
                    throw new IOException("Private resource file invalid");
                total+=f.length();if(total>MAX_TOTAL||!sha(f,MAX_FILE).equals(parts[0]))
                    throw new IOException("Private resource hash mismatch");
            }
        }
        for(String required:Arrays.asList("arz_dict","en_dict","phondata","phontab","phonindex","intonations","lang/sem/arz"))
            if(!paths.contains(required))throw new IOException("Required private data absent");
        Set<String> observed=new HashSet<>();collect(data,data,observed);
        if(!observed.equals(paths))throw new IOException("Unexpected private data files");
    }
    private static void collect(File root,File current,Set<String> found)throws IOException{
        File[] files=current.listFiles();if(files==null)throw new IOException("Private data unreadable");
        for(File f:files){if(!f.getCanonicalFile().equals(f.getAbsoluteFile()))throw new IOException("Private data symlink");
            if(f.isDirectory())collect(root,f,found);
            else if(f.isFile()){String relative=f.getPath().substring(root.getPath().length()+1).replace(File.separatorChar,'/');found.add(relative);if(found.size()>1024)throw new IOException("Private data too large");}
            else throw new IOException("Unexpected private data file type");}
    }
    /** Expected manifest digest must come from a trusted pinned artifact, not the data itself. */
    public static CaireneRawJni open(File root,File manifest,String expectedSha)throws IOException{
        File canonical=root.getCanonicalFile();verify(canonical,manifest,expectedSha);
        return new CaireneRawJni(nativeOpen(encode(canonical.getPath())));
    }
    public synchronized String ipa(String normalizedRecord)throws IOException{
        if(handle==0)throw new IOException("Raw engine closed");
        if(normalizedRecord==null||normalizedRecord.isEmpty()||normalizedRecord.length()>8192||normalizedRecord.indexOf('\0')>=0||
            normalizedRecord.indexOf('\n')>=0||normalizedRecord.indexOf('\r')>=0)throw new IOException("Invalid normalized record");
        byte[] bytes=encode(normalizedRecord);if(bytes.length>8192)throw new IOException("Record exceeds byte bound");
        return decode(nativeIpa(handle,bytes));
    }
    @Override public synchronized void close()throws IOException{
        long h=handle;handle=0;if(h!=0)nativeClose(h);
    }
}
