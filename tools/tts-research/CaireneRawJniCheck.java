package com.iamahmedgamal.reader;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
public final class CaireneRawJniCheck {
    interface Io {void run()throws Exception;}
    static void reject(Io f)throws Exception{try{f.run();throw new AssertionError("Expected rejection");}catch(IOException expected){}}
    public static void main(String[] args)throws Exception{
        File root=new File(args[0]),manifest=new File(args[1]);String hash=args[2];
        List<String> words=new ArrayList<>();try(BufferedReader in=new BufferedReader(new InputStreamReader(System.in,StandardCharsets.UTF_8))){
            String w;while((w=in.readLine())!=null)words.add(w);}
        reject(()->CaireneRawJni.open(root,manifest,new String(new char[64]).replace('\0','0')));
        int count=1;
        CaireneRawJni n=CaireneRawJni.open(root,manifest,hash);
        try{
            reject(()->CaireneRawJni.open(root,manifest,hash));count++;
            for(String bad:Arrays.asList("","a\nb","a\rb","a\0b","\uD800",new String(new char[8193]).replace('\0','a'))){reject(()->n.ipa(bad));count++;}
            List<String> expected=new ArrayList<>();for(String word:words){String out=n.ipa(word);expected.add(out);System.out.println(out);}
            ExecutorService pool=Executors.newFixedThreadPool(8);
            try{
                List<Future<String>> fs=new ArrayList<>();for(String word:words)fs.add(pool.submit(()->n.ipa(word)));
                for(int i=0;i<fs.size();i++){if(!expected.get(i).equals(fs.get(i).get()))throw new AssertionError("Concurrent order mismatch "+i);count++;}
            }finally{pool.shutdownNow();}
        }finally{n.close();}
        reject(()->n.ipa("تجربة"));count++; n.close();count++;
        try(CaireneRawJni next=CaireneRawJni.open(root,manifest,hash)){if(next.ipa("النهارده صحيت بدري").isEmpty())throw new AssertionError("Reopen failed");count++;}
        System.err.println("Boundaries and parallel checks: "+count);
    }
}
