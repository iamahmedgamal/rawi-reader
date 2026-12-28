import com.iamahmedgamal.reader.CairenePlanning;
import com.iamahmedgamal.reader.CaireneIpaTokenizer;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

final class CairenePlanningCheck {
    private static int checks;
    private static void same(String a,String b,String name){
        if(!a.equals(b))throw new AssertionError(name+"\nactual "+a+"\nexpected "+b);checks++;
    }
    private static String enc(String s){return Base64.getEncoder().encodeToString(s.getBytes(StandardCharsets.UTF_8));}
    private static String dec(String s){return new String(Base64.getDecoder().decode(s),StandardCharsets.UTF_8);}
    private static String serial(CairenePlanning.Plan plan){
        List<String> parts=new ArrayList<>();
        for(CairenePlanning.Phrase p:plan.phrases){
            List<String> runs=new ArrayList<>();
            for(CairenePlanning.Run r:p.runs)
                runs.add(r.kind+"~"+enc(r.text)+"~"+(r.prefix==null?"-":enc(r.prefix))+"~"+(r.article==null?"-":enc(r.article)));
            parts.add(enc(p.text)+"~"+enc(p.punctuation)+"~"+String.join(",",runs));
        }
        return String.join(";",parts);
    }
    private static String wordSerial(List<List<CaireneIpaTokenizer.Phone>> words){
        List<String> ws=new ArrayList<>();
        for(List<CaireneIpaTokenizer.Phone> w:words){
            List<String> ps=new ArrayList<>();
            for(CaireneIpaTokenizer.Phone p:w)ps.add(enc(p.text)+":"+p.stress+":"+p.optional);
            ws.add(String.join(",",ps));
        }
        return String.join(";",ws);
    }
    public static void main(String[] args)throws Exception{
        if(args.length!=2)throw new IllegalArgumentException("corpus.tsv expected.tsv");
        Map<String,String> corpus=new LinkedHashMap<>();
        for(String line:Files.readAllLines(Paths.get(args[0]),StandardCharsets.UTF_8)){
            String[] f=line.split("\\t",2);corpus.put(f[0],f[1]);
        }
        int plans=0,ipa=0,articles=0;
        for(String row:Files.readAllLines(Paths.get(args[1]),StandardCharsets.UTF_8)){
            String[] f=row.split("\\t",-1);
            switch(f[0]){
                case "symbols":
                    List<String> symbols=new ArrayList<>();
                    for(String s:CaireneIpaTokenizer.symbols())symbols.add(enc(s));
                    same(String.join(",",symbols),f[1],"exact inventory order");break;
                case "plan":
                    CairenePlanning.Plan p=CairenePlanning.plan(corpus.get(f[1]));
                    same(enc(p.normalized),f[2],f[1]+" normalization");
                    same(enc(p.arabicContext),f[3],f[1]+" shared sentence context");
                    same(serial(p),f[4],f[1]+" phrases and runs");plans++;break;
                case "ipa":
                    same(wordSerial(CaireneIpaTokenizer.arabicWords(dec(f[2]))),f[3],"IPA-"+f[1]);ipa++;break;
                case "article":
                    same(wordSerial(Collections.singletonList(CaireneIpaTokenizer.article(dec(f[1]),dec(f[2]),dec(f[3]),f[4].equals("1")))),f[5],"article "+articles);articles++;break;
                default:throw new AssertionError("Unknown fixture record");
            }
        }
        if(plans!=100||ipa!=20||articles!=48)throw new AssertionError("Incomplete expected upstream corpus");
        System.out.printf("ALL PASS (%d checks: %d normalization/context/run inputs, %d IPA inputs, %d article inputs, exact 84-symbol inventory)%n",checks,plans,ipa,articles);
    }
}
