package com.iamahmedgamal.reader;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Research-only Java port of deterministic phrase/run planning from upstream TinyVoca arzcs-1
 * code/tiny_voca/text.py, pinned revision 608ae276, git blob 0baee615bec56eb62715a9760c86bdd6965d2ea4,
 * Apache-2.0. Ported/modified for Android by ReadVox; see accompanying upstream license.
 * This class does not pronounce text or substitute for the custom Cairene/English frontends.
 */
public final class CairenePlanning {
    private CairenePlanning() {}
    private static final int U = Pattern.UNICODE_CHARACTER_CLASS;
    private static final Pattern NUMBER_SEP = Pattern.compile("(?<=\\d)([.,:])(?=\\d)", U);
    private static final Pattern PAUSE = Pattern.compile("[،,.؟?!:;؛…]+");
    private static final Pattern AR_LETTER = Pattern.compile("[ء-يٱ]");
    private static final Pattern ASCII_WORD = Pattern.compile("[A-Za-z0-9]");
    private static final Pattern LATIN = Pattern.compile("^[A-Za-z][A-Za-z0-9']*$|^[0-9]+[A-Za-z][A-Za-z0-9']*$");
    private static final Pattern DIGITS = Pattern.compile("^[0-9\\uE0A1\\uE0A2\\uE0A3]+$");
    private static final Pattern ARTICLE = Pattern.compile("^(?<pre>[وف]?[بك]?|[وف]?ع)(?<al>ال|لل)ـ$|^(?<only>[وف]?[بكل])ـ$");
    private static String replace(String t,String regex,String replacement) {
        return Pattern.compile(regex,U).matcher(t).replaceAll(replacement);
    }
    private static String spaces(String t) { return replace(t,"\\s+"," ").trim(); }

    /** Matches upstream normalization; source text identity must still use the exact original. */
    public static String normalize(String input) {
        String t=Normalizer.normalize(input,Normalizer.Form.NFC).replace('’','\'').replace('‘','\'');
        Matcher sep=NUMBER_SEP.matcher(t); StringBuffer held=new StringBuffer();
        while(sep.find()) {
            String mark=sep.group(1);
            sep.appendReplacement(held,mark.equals(".")?"\uE0A1":mark.equals(",")?"\uE0A2":"\uE0A3");
        }
        sep.appendTail(held);t=held.toString();
        t=replace(t,"ـ(?!\\s*[A-Za-z0-9])","");
        t=replace(t,"(?<=[A-Za-z0-9])\\+\\+"," plus plus");
        t=replace(t,"(?<=[A-Za-z0-9])\\s*\\+\\s*(?=[A-Za-z0-9])"," plus ");
        t=replace(t,"(?<=[A-Za-z])\\s*&\\s*(?=[A-Za-z])"," and ").replace("&"," و ");
        t=replace(t,"[\"«»“”()\\[\\]{}<>*_~\u0060|/\\\\]"," ");
        t=replace(t,"(?<=[A-Za-z0-9])-(?=[A-Za-z0-9])"," ");
        t=replace(t,"\\s*-\\s*"," ");
        t=replace(t,"(?<=[A-Za-z])\\.(?=[A-Za-z])"," dot ");
        t=replace(t,"(?<=[0-9])(?=[ء-ي])|(?<=[ء-ي])(?=[0-9])"," ");
        t=replace(t,"ـ\\s*","ـ ");
        return spaces(t);
    }

    /** Exact Arabic sentence cues passed to custom arz context; not a transcript to upload. */
    public static String arabicContext(String input) {
        return spaces(replace(input,"[A-Za-z][A-Za-z0-9'.]*|ـ"," "));
    }

    public static final class Run {
        public final String kind,text,prefix,article;
        Run(String kind,String text,String prefix,String article) {
            this.kind=kind;this.text=text;this.prefix=prefix;this.article=article;
        }
        Run extend(String word) {return new Run(kind,text+" "+word,prefix,article);}
    }
    public static final class Phrase {
        public final String text,punctuation;
        public final List<Run> runs;
        Phrase(String text,String punctuation) {
            this.text=text;this.punctuation=punctuation;
            this.runs=Collections.unmodifiableList(CairenePlanning.runs(text));
        }
    }
    public static final class Plan {
        public final String normalized,arabicContext;
        public final List<Phrase> phrases;
        public final List<String> arabicRuns;
        Plan(String n,String ctx,List<Phrase> p) {
            normalized=n;arabicContext=ctx;phrases=Collections.unmodifiableList(p);
            List<String> ar=new ArrayList<>();
            for(Phrase phrase:p)for(Run run:phrase.runs)if("ar".equals(run.kind))ar.add(run.text);
            arabicRuns=Collections.unmodifiableList(ar);
        }
    }

    public static Plan plan(String input) {
        String normalized=normalize(input);
        List<Phrase> out=new ArrayList<>();
        Matcher m=PAUSE.matcher(normalized);
        int start=0;
        while(m.find()) {
            appendPhrase(out,normalized.substring(start,m.start()).trim(),m.group().substring(0,1));
            start=m.end();
        }
        appendPhrase(out,normalized.substring(start).trim(),"");
        return new Plan(normalized,arabicContext(input),out);
    }
    private static void appendPhrase(List<Phrase> out,String text,String punctuation) {
        if(!text.isEmpty()&&(AR_LETTER.matcher(text).find()||ASCII_WORD.matcher(text).find()))
            out.add(new Phrase(text,punctuation));
        else if(!punctuation.isEmpty()&&!out.isEmpty()) {
            Phrase prev=out.get(out.size()-1);
            if(prev.punctuation.isEmpty())out.set(out.size()-1,new Phrase(prev.text,punctuation));
        }
    }
    private static String restoreNumbers(String w) {
        return w.replace('\uE0A1','.').replace('\uE0A2',',').replace('\uE0A3',':');
    }
    public static List<Run> runs(String phrase) {
        List<Run> out=new ArrayList<>();
        for(String token:spaces(phrase).split(" ")) {
            if(token.isEmpty())continue;
            Matcher m=ARTICLE.matcher(token);
            if(m.matches()) {
                String al=m.group("al");
                String pre=al!=null?m.group("pre"):m.group("only");
                out.add(new Run("art","",pre==null?"":pre,al==null?"":al));
                continue;
            }
            String w=token,kind;
            if(LATIN.matcher(w).matches())kind="en";
            else if(DIGITS.matcher(w).matches()) {
                kind=!out.isEmpty()&&out.get(out.size()-1).kind.equals("en")?"en":"ar";
                w=restoreNumbers(w);
                if(kind.equals("en"))w=w.replace("."," point ");
            } else if(AR_LETTER.matcher(w).find())kind="ar";
            else continue;
            Run last=out.isEmpty()?null:out.get(out.size()-1);
            if(last!=null&&last.kind.equals(kind)) {
                out.set(out.size()-1,last.extend(w));
            } else {
                String pre=null,al=null;
                if(last!=null&&last.kind.equals("art")) {
                    out.remove(out.size()-1);pre=last.prefix;al=last.article;
                    if(!kind.equals("en")) {w=pre+al+w;pre=null;al=null;}
                }
                out.add(new Run(kind,w,pre,al));
            }
        }
        List<Run> filtered=new ArrayList<>();
        for(Run run:out)if(!run.kind.equals("art"))filtered.add(run);
        return filtered;
    }
}
