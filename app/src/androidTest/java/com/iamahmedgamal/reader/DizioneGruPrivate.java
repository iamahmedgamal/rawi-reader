// Derived from pinned Apache-2.0 dizione/g2p.py; fixed official model layout only.
// Research test code. No third-party weights distributed.
package com.iamahmedgamal.reader;
import java.io.*;
import java.security.*;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.*;
public final class DizioneGruPrivate {
    static final int WIDTH=64,HIDDEN=127,SLOTS=2,CLASSES=70,PARAMS=458682;
    static final String LETTERS="abcdefghijklmnopqrstuvwxyz'";
    static final String[] SYMBOLS=("AA0 AA1 AA2 AE0 AE1 AE2 AH0 AH1 AH2 AO0 AO1 AO2 AW0 AW1 AW2 AY0 AY1 AY2 B CH D DH EH0 EH1 EH2 ER0 ER1 ER2 EY0 EY1 EY2 F G HH IH0 IH1 IH2 IY0 IY1 IY2 JH K L M N NG OW0 OW1 OW2 OY0 OY1 OY2 P R S SH T TH UH0 UH1 UH2 UW0 UW1 UW2 V W Y Z ZH").split(" ");
    final float[] slot,embed,outWeight,outBias;
    final Gru[][] layers=new Gru[2][2];
    static float[] read(DataInputStream in,int n)throws IOException{float[] a=new float[n];for(int i=0;i<n;i++){a[i]=in.readFloat();if(!Float.isFinite(a[i]))throw new IOException("Nonfinite weight");}return a;}
    static class Gru{
        final int in;final float[] ih,hh,bi,bh;
        Gru(DataInputStream s,int d)throws IOException{in=d;ih=read(s,3*HIDDEN*d);hh=read(s,3*HIDDEN*HIDDEN);bi=read(s,3*HIDDEN);bh=read(s,3*HIDDEN);}
        float[][] apply(float[][] x,boolean reverse){
            float[][] y=new float[x.length][HIDDEN];float[] state=new float[HIDDEN],next=new float[HIDDEN],ip=new float[3*HIDDEN],rec=new float[3*HIDDEN];
            for(int k=0;k<x.length;k++){
                int t=reverse?x.length-1-k:k;
                for(int j=0;j<3*HIDDEN;j++){
                    float s=0,r=0;int wi=j*in,wh=j*HIDDEN;
                    for(int i=0;i<in;i++)s+=x[t][i]*ih[wi+i];
                    for(int i=0;i<HIDDEN;i++)r+=state[i]*hh[wh+i];
                    ip[j]=s+bi[j];rec[j]=r+bh[j];
                }
                for(int j=0;j<HIDDEN;j++){
                    float reset=sigmoid(ip[j]+rec[j]),update=sigmoid(ip[HIDDEN+j]+rec[HIDDEN+j]);
                    float cand=(float)Math.tanh(ip[2*HIDDEN+j]+reset*rec[2*HIDDEN+j]);
                    next[j]=(1f-update)*cand+update*state[j];
                }
                System.arraycopy(next,0,state,0,HIDDEN);System.arraycopy(state,0,y[t],0,HIDDEN);
            }
            return y;
        }
    }
    static float sigmoid(float x){return (float)(1.0/(1.0+Math.exp(-x)));}
    public DizioneGruPrivate(File file,String expected)throws Exception{
        if(file.length()!=8+4L*PARAMS||expected==null||!expected.matches("[a-f0-9]{64}"))throw new IOException("Private model identity invalid");
        MessageDigest sha=MessageDigest.getInstance("SHA-256");
        try(DataInputStream s=new DataInputStream(new BufferedInputStream(new DigestInputStream(new FileInputStream(file),sha)))){
            byte[] magic=new byte[8];s.readFully(magic);if(!Arrays.equals(magic,"RVDZG001".getBytes(StandardCharsets.US_ASCII)))throw new IOException("Model header invalid");
            slot=read(s,2*WIDTH);embed=read(s,28*WIDTH);
            for(int l=0;l<2;l++)for(int d=0;d<2;d++)layers[l][d]=new Gru(s,l==0?WIDTH:2*HIDDEN);
            outWeight=read(s,CLASSES*2*HIDDEN);outBias=read(s,CLASSES);
            if(s.read()!=-1)throw new IOException("Unexpected model data");
        }
        StringBuilder hex=new StringBuilder();for(byte b:sha.digest())hex.append(String.format(Locale.ROOT,"%02x",b&255));if(!hex.toString().equals(expected))throw new IOException("Private model checksum mismatch");
    }
    public String spellable(String word){
        if(word==null||word.length()>128)throw new IllegalArgumentException("Word outside bounded input");
        String norm=Normalizer.normalize(word.toLowerCase(Locale.ROOT),Normalizer.Form.NFKD);StringBuilder s=new StringBuilder();
        for(int i=0;i<norm.length();i++)if(LETTERS.indexOf(norm.charAt(i))>=0)s.append(norm.charAt(i));
        String v=s.toString().replaceAll("^'+|'+$","");if(v.length()>64)throw new IllegalArgumentException("Word exceeds 64 letters");return v;
    }
    public List<String> predict(String word){
        String plain=spellable(word);if(plain.isEmpty())return Collections.emptyList();
        float[][] x=new float[plain.length()*SLOTS][WIDTH];
        for(int i=0;i<plain.length();i++){int id=LETTERS.indexOf(plain.charAt(i))+1;
            for(int s=0;s<SLOTS;s++)for(int j=0;j<WIDTH;j++)x[2*i+s][j]=embed[id*WIDTH+j]+slot[s*WIDTH+j];}
        for(int l=0;l<2;l++){float[][] a=layers[l][0].apply(x,false),b=layers[l][1].apply(x,true);x=new float[a.length][2*HIDDEN];
            for(int t=0;t<a.length;t++){System.arraycopy(a[t],0,x[t],0,HIDDEN);System.arraycopy(b[t],0,x[t],HIDDEN,HIDDEN);}}
        List<String> out=new ArrayList<>();int previous=0;
        for(float[] frame:x){float best=-Float.MAX_VALUE;int label=0;for(int j=0;j<CLASSES;j++){float z=0;for(int i=0;i<2*HIDDEN;i++)z+=frame[i]*outWeight[j*2*HIDDEN+i];z+=outBias[j];if(z>best){best=z;label=j;}}
            if(label!=previous&&label!=0)out.add(SYMBOLS[label-1]);previous=label;}
        return out;
    }
    public static void main(String[] args)throws Exception{
        DizioneGruPrivate m=new DizioneGruPrivate(new File(args[0]),args[1]);
        BufferedReader in=new BufferedReader(new InputStreamReader(System.in,StandardCharsets.UTF_8));String w;
        while((w=in.readLine())!=null)System.out.println(String.join(" ",m.predict(w)));
    }
}
