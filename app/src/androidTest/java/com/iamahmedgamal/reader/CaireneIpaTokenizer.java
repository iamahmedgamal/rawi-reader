package com.iamahmedgamal.reader;

import java.util.*;

/**
 * Research-only port of upstream TinyVoca arzcs-1 symbol order, Arabic IPA tokenizer and article
 * assimilation (text.py, revision 608ae276, git blob 0baee615bec56eb62715a9760c86bdd6965d2ea4).
 * Apache-2.0; modified for ReadVox. No phoneme generation, dictionary or voice bundled.
 */
public final class CaireneIpaTokenizer {
    private CaireneIpaTokenizer() {}
    private static final String[] SPECIALS={"<pad>","<bos>","<eos>","<sp>","<unk>"};
    private static final String[] PUNCT={",",".","?","!",";",":","…"};
    private static final String[] AR_C={"b","t","d","k","ɡ","q","ʔ","f","v","p","s","z","ʃ","ʒ","x","ɣ","ħ","ʕ","h","m","n","l","r","w","j"};
    private static final String[] AR_V={"a","aː","i","iː","u","uː","e","eː","o","oː","ɑ","ɑː"};
    private static final String[] EN_C={"p","b","t","d","k","ɡ","f","v","θ","ð","s","z","ʃ","ʒ","h","m","n","ŋ","l","ɹ","j","w","tʃ","dʒ","ɾ","ʔ"};
    private static final String[] EN_V={"ə","ɐ","ɚ","ᵻ","ɪ","i","iː","ɛ","æ","ʌ","ɑː","ɔ","ɔː","ʊ","uː","ɜː","eɪ","aɪ","ɔɪ","oʊ","aʊ","iə","oː","ɑːɹ","ɔːɹ","oːɹ","ɪɹ","ɛɹ","ʊɹ","aɪɚ","aɪə","əl","n̩"};
    private static final Set<String> CONSONANTS=new LinkedHashSet<>(Arrays.asList(AR_C));
    private static final Set<String> AR_CONSONANTS=new HashSet<>(Arrays.asList(AR_C));
    private static final Set<String> SUN_EN=new HashSet<>(Arrays.asList("t","d","s","z","n","l","ɹ","ʃ","θ","ð"));
    private static final Set<String> PUNCT_SET=new HashSet<>(Arrays.asList(PUNCT));
    private static final Set<String> PHONES=new LinkedHashSet<>();
    private static final Map<String,Integer> IDS=new LinkedHashMap<>();
    static {
        CONSONANTS.addAll(Arrays.asList(EN_C));
        PHONES.addAll(CONSONANTS); PHONES.addAll(Arrays.asList(AR_V)); PHONES.addAll(Arrays.asList(EN_V));
        List<String> all=new ArrayList<>(Arrays.asList(SPECIALS));
        all.addAll(Arrays.asList(PUNCT));all.addAll(PHONES);
        for(String s:all)IDS.put(s,IDS.size());
        if(IDS.size()!=84)throw new AssertionError("Pinned symbol contract mismatch");
    }
    public static List<String> symbols(){return Collections.unmodifiableList(new ArrayList<>(IDS.keySet()));}
    public static int id(String phone){return IDS.containsKey(phone)?IDS.get(phone):4;}
    public static final class Phone {
        public final String text;public final int stress,optional;
        public Phone(String t,int s,int o){text=t;stress=s;optional=o;}
    }

    /** Split IPA from the actual custom arz engine; unknown phones remain visible, never guessed. */
    public static List<List<Phone>> arabicWords(String ipa){
        List<List<Phone>> words=new ArrayList<>();
        for(String word:ipa.split("(?U)\\s+")) {
            if(word.isEmpty())continue;
            int[] cp=word.codePoints().toArray();
            List<Phone> cur=new ArrayList<>();
            int pending=0;
            for(int i=0;i<cp.length;) {
                String ch=new String(Character.toChars(cp[i]));
                if(ch.equals("ˈ")||ch.equals("ˌ")){pending=ch.equals("ˈ")?1:2;i++;continue;}
                boolean longer=i+1<cp.length&&cp[i+1]=='ː';
                if("aiueoɑ".contains(ch)) {
                    cur.add(new Phone(ch+(longer?"ː":""),pending,0));pending=0;
                } else if(AR_CONSONANTS.contains(ch)){
                    cur.add(new Phone(ch,0,0));if(longer)cur.add(new Phone(ch,0,0));
                } else if(ch.equals("ː"))longer=false;
                else cur.add(new Phone(ch,0,0));
                i+=longer?2:1;
            }
            if(!cur.isEmpty())words.add(cur);
        }
        return words;
    }
    private static String[] prefix(char ch) {
        switch(ch){
            case 'و':return new String[]{"w","i"};case 'ف':return new String[]{"f","a"};
            case 'ب':return new String[]{"b","i"};case 'ك':return new String[]{"k","a"};
            case 'ع':return new String[]{"ʕ","a"};case 'ل':return new String[]{"l","i"};
            default:throw new IllegalArgumentException("Unsupported article prefix");
        }
    }
    /** Cairene article before an English word, with original optional flags and assimilation. */
    public static List<Phone> article(String pre,String al,String firstPhone,boolean phraseInitial){
        List<Phone> out=new ArrayList<>();
        for(char ch:pre.toCharArray())for(String p:prefix(ch))out.add(new Phone(p,0,0));
        if(al.equals("لل")) {out.add(new Phone("l",0,0));out.add(new Phone("i",0,0));}
        else if(al.isEmpty())return out;
        else if(pre.isEmpty()) {
            if(phraseInitial){out.add(new Phone("ʔ",0,1));out.add(new Phone("i",0,0));}
            else out.add(new Phone("i",0,1));
        }
        out.add(new Phone(SUN_EN.contains(firstPhone)?firstPhone:"l",0,0));
        return out;
    }
}
