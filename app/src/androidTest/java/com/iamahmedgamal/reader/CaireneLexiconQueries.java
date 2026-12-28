// Derived from pinned Apache-2.0 upstream arz_frontend/lexicon.py.
// Isolated test-only exact lexical query port, not full semantic inference.
package com.iamahmedgamal.reader;
import java.io.IOException;
import java.util.*;
import java.util.regex.*;
public final class CaireneLexiconQueries {
    final CaireneContextIndex index;
    public CaireneLexiconQueries(CaireneContextIndex index){this.index=Objects.requireNonNull(index);}
    public static final class Feature {
        public final String lemma,tense,person,raw;
        public final List<String> clitics;
        public final boolean wa,neg;
        Feature(String raw){
            this.raw=raw; int c=raw.indexOf(':');lemma=c<0?raw:raw.substring(0,c);
            String form=c<0?"":raw.substring(c+1);String[] parts=form.split("\\+",-1);
            wa=parts[0].equals("wa"); int headIndex=wa?1:0;
            String head=parts.length>headIndex?parts[headIndex]:"";
            List<String> cs=new ArrayList<>();boolean n=false;
            for(int i=headIndex+1;i<parts.length;i++){if(parts[i].equals("neg"))n=true;else cs.add(parts[i]);}
            clitics=Collections.unmodifiableList(cs);neg=n;
            String[] bits=head.split("\\.",-1);tense=bits[0];String p=bits.length>1?bits[bits.length-1]:"";
            person=Arrays.asList("adj","ap","pp").contains(tense)?p.replaceFirst("\\(.*\\)$",""):p;
        }
        String withPerson(String p,String addressee){
            int c=raw.indexOf(':');String[] parts=(c<0?"":raw.substring(c+1)).split("\\+",-1);
            for(int i=0;i<parts.length;i++){
                String x=parts[i];
                if(nonempty(p)&&x.startsWith("perf.")&&Arrays.asList(".1s",".3fs",".2fs",".2ms").stream().anyMatch(x::endsWith))
                    parts[i]=x.substring(0,x.lastIndexOf('.'))+"."+p;
                else if(nonempty(addressee)&&x.matches("^(obj|dat|poss)\\.2(ms|fs)$"))
                    parts[i]=x.substring(0,x.length()-2)+(addressee.equals("f")?"fs":"ms");
            }
            return lemma+":"+String.join("+",parts);
        }
    }
    private static final class Row {
        final String mnem,raw;final List<Feature> forms=new ArrayList<>();
        Row(String m,String f){mnem=m;raw=f;for(String x:f.split(",",-1)){x=x.trim();if(x.contains(":")&&!x.startsWith("voice:"))forms.add(new Feature(x));}}
    }
    private List<Row> rows(String spelling)throws IOException{
        String raw=index.lookup(spelling).readings;List<Row> out=new ArrayList<>();
        if(raw.isEmpty())return out;
        for(String r:raw.split("\n",-1)){int i=r.indexOf('\t');if(i<0)throw new IOException("Malformed context reading");out.add(new Row(r.substring(0,i),r.substring(i+1)));}
        return out;
    }
    private static boolean nonempty(String s){return s!=null&&!s.isEmpty();}
    private static Row choose(List<Row> rs,String base){if(nonempty(base))for(Row r:rs)if(r.mnem.equals(base))return r;return rs.get(0);}
    private static boolean sameClitics(Feature a,Feature b){return a.neg==b.neg&&a.clitics.equals(b.clitics);}
    private static boolean person(Feature f,String t,Collection<String> p){return f.tense.equals(t)&&p.contains(f.person);}
    public String defaultKind(String spelling)throws IOException{
        List<Row> rs=rows(spelling);if(rs.isEmpty())return null;Row r=rs.get(0);
        if(r.forms.isEmpty())return r.raw.contains("voice:default")?"voice\t":null;
        Feature f=r.forms.get(0);return f.tense+"\t"+f.person;
    }
    public String alternativeForm(String spelling,String tense,Collection<String> persons,String base)throws IOException{
        List<Row> rs=rows(spelling);if(rs.isEmpty())return null;Row row=choose(rs,base);Feature d=null;
        if(row.forms.isEmpty()){
            for(Row r:rs)if(!r.forms.isEmpty()){d=r.forms.get(0);break;}
            if(d==null)return null;
        }else{d=row.forms.get(0);for(Feature f:row.forms)if(person(f,tense,persons))return null;}
        for(Row r:rs)for(Feature f:r.forms)if(person(f,tense,persons)&&sameClitics(f,d)&&!r.mnem.equals(row.mnem))return r.mnem;
        return null;
    }
    public String classAlternative(String spelling,String kind)throws IOException{
        List<Row> rs=rows(spelling);if(rs.isEmpty())return null;
        if(kind.equals("formI")){
            Feature ref=null;for(Row r:rs)if(!r.forms.isEmpty()&&!r.forms.get(0).lemma.endsWith("#I")){ref=r.forms.get(0);break;}
            for(Row r:rs)for(Feature f:r.forms)if(f.lemma.endsWith("#I")&&(ref==null||(f.tense.equals(ref.tense)&&f.person.equals(ref.person)&&sameClitics(f,ref))))return r.mnem;
        }else for(Row r:rs)for(Feature f:r.forms)if(f.tense.equals("pp"))return r.mnem;
        return null;
    }
    public String classBase(String spelling,String cls)throws IOException{
        for(Row r:rows(spelling))for(Feature f:r.forms)if(f.lemma.endsWith(cls)&&person(f,"perf",Arrays.asList("1s","2ms")))return r.mnem;
        return null;
    }
    public List<String> bases(String spelling)throws IOException{
        List<String> out=new ArrayList<>();for(Row r:rows(spelling))for(String x:r.raw.split(",",-1)){
            Feature f=new Feature(x.trim());if(person(f,"perf",Arrays.asList("1s","2ms"))&&!out.contains(r.mnem))out.add(r.mnem);}
        return out;
    }
    private static int prefix(String a,String b){int n=0;int[] aa=a.codePoints().toArray(),bb=b.codePoints().toArray();while(n<aa.length&&n<bb.length&&aa[n]==bb[n])n++;return n;}
    public String alternative(String spelling,String p,String addr,String base)throws IOException{
        List<Row> rs=rows(spelling);if(rs.isEmpty())return null;Row row=choose(rs,base);
        List<String> wants=new ArrayList<>();for(Feature f:row.forms)if(!nonempty(p)||person(f,"perf",Arrays.asList("1s","2ms")))wants.add(f.withPerson(p,addr));
        if(wants.isEmpty())return null;
        List<String> hits=new ArrayList<>();
        for(String want:wants)for(Row r:rs)if(!r.mnem.equals(row.mnem))for(String x:r.raw.split(",",-1))if(want.equals(x.trim())){hits.add(r.mnem);break;}
        if(!hits.isEmpty()){hits.sort((a,b)->Integer.compare(prefix(b,row.mnem),prefix(a,row.mnem)));return hits.get(0);}
        return nonempty(p)&&nonempty(addr)?alternative(spelling,p,null,base):null;
    }
    private static final Pattern TOK=Pattern.compile("s\\[|t\\[|z\\[|dH|gH|a\\.|i\\.|u\\.|.");
    private static final Set<String> EMPH=new HashSet<>(Arrays.asList("s[","t[","z[","dH")),SKIP=new HashSet<>(Arrays.asList(":","'","|",","));
    public static String spread(String mnem){
        List<String> t=new ArrayList<>();Matcher match=TOK.matcher(mnem);while(match.find())t.add(match.group());
        if(Collections.disjoint(t,EMPH))return mnem;List<String> out=new ArrayList<>(t);
        for(int k=0;k<t.size();k++){String x=t.get(k);if(x.equals("a"))out.set(k,"a.");
            else if(x.equals("i")||x.equals("u")){int n=k+1,p=k-1;while(n<t.size()&&SKIP.contains(t.get(n)))n++;while(p>=0&&SKIP.contains(t.get(p)))p--;if(n<t.size()&&EMPH.contains(t.get(n))||p>=0&&EMPH.contains(t.get(p)))out.set(k,x+".");}}
        return String.join("",out);
    }
}
