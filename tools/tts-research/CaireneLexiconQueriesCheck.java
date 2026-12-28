package com.iamahmedgamal.reader;
import java.io.*;
import java.util.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
public final class CaireneLexiconQueriesCheck {
    static String d(String s){return s.equals("-")?null:new String(Base64.getDecoder().decode(s),StandardCharsets.UTF_8);}
    public static void main(String[] args)throws Exception{
        if(args.length!=5)throw new IllegalArgumentException("file, file sha, runtime sha, cache sha, vectors");
        try(CaireneContextIndex index=CaireneContextIndex.open(new File(args[0]),args[1],args[2],args[3])){
            CaireneLexiconQueries q=new CaireneLexiconQueries(index);int n=0;Map<String,Integer> counts=new TreeMap<>();
            try(BufferedReader f=Files.newBufferedReader(Paths.get(args[4]),StandardCharsets.UTF_8)){
                String line;while((line=f.readLine())!=null){String[] p=line.split("\t",-1);String op=p[0],key=d(p[1]),a=d(p[2]),b=d(p[3]),c=d(p[4]),expected=d(p[5]),got;
                    switch(op){
                        case "default":got=q.defaultKind(key);break;
                        case "bases":got=String.join("\t",q.bases(key));break;
                        case "classAlt":got=q.classAlternative(key,a);break;
                        case "classBase":got=q.classBase(key,a);break;
                        case "form":got=q.alternativeForm(key,a,Arrays.asList(b.split("\\+")),c);break;
                        case "alt":got=q.alternative(key,a,b,c);break;
                        case "spread":got=CaireneLexiconQueries.spread(key);break;
                        case "feature":CaireneLexiconQueries.Feature ft=new CaireneLexiconQueries.Feature(key);got=String.join("\t",ft.lemma,ft.tense,ft.person,String.join("+",ft.clitics),String.valueOf(ft.wa),String.valueOf(ft.neg),ft.withPerson("3fs","f"));break;
                        default:throw new AssertionError("Unknown query");
                    }
                    if(!Objects.equals(expected,got))throw new AssertionError("Mismatch at "+n+" "+op);
                    n++;counts.put(op,counts.getOrDefault(op,0)+1);
                }
            }
            System.out.println("PASS "+n+" exact "+counts);
        }
    }
}
