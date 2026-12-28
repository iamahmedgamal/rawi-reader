package com.iamahmedgamal.reader;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtSession;
import java.io.*;
import java.nio.FloatBuffer;
import java.nio.LongBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/** Private benchmark only; no app playback integration and no bundled model. */
public final class TinyVocaNeuralGraphLab implements AutoCloseable {
    public static final String MODEL_SHA256 = CairenePreparedSentence.MODEL_SHA256;
    private static final Set<String> INPUTS = new HashSet<>(Arrays.asList("tokens", "stress", "voice", "speed"));
    private static final Set<String> OUTPUTS = new HashSet<>(Arrays.asList("audio", "durations"));
    private final OrtEnvironment env = OrtEnvironment.getEnvironment();
    private final OrtSession session;

    public TinyVocaNeuralGraphLab(File model) throws Exception {
        if (!model.isFile() || model.length() != 27285164 || !MODEL_SHA256.equals(sha256(model)))
            throw new IllegalArgumentException("Missing or mismatched official research graph");
        try (OrtSession.SessionOptions options = new OrtSession.SessionOptions()) {
            options.setIntraOpNumThreads(1);
            options.setInterOpNumThreads(1);
            OrtSession opened = env.createSession(model.getAbsolutePath(), options);
            if (!opened.getInputNames().equals(INPUTS) || !opened.getOutputNames().equals(OUTPUTS)) {
                opened.close();
                throw new IllegalArgumentException("Unexpected graph contract");
            }
            session = opened;
        }
    }
    public static String sha256(File file) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new FileInputStream(file)) {
            byte[] b = new byte[65536]; int n;
            while ((n = in.read(b)) != -1) md.update(b, 0, n);
        }
        StringBuilder s = new StringBuilder();
        for (byte b : md.digest()) s.append(String.format(Locale.ROOT,"%02x",b & 255));
        return s.toString();
    }
    private static long[] numbers(String csv) {
        String[] pieces = csv.split(","); long[] a = new long[pieces.length];
        for(int i=0;i<a.length;i++) a[i]=Long.parseLong(pieces[i]);
        return a;
    }
    private Audio infer(long[] tokens, long[] stress, int voice) throws Exception {
        if (tokens.length < 3 || tokens.length > 150 || stress.length != tokens.length ||
            tokens[0] != 1 || tokens[tokens.length-1] != 2 || voice < 0 || voice > 1)
            throw new IllegalArgumentException("Invalid bounded golden input");
        for(int i=0;i<tokens.length;i++) if(tokens[i]<0 || tokens[i]>=84 || tokens[i]==4 || stress[i]<0 || stress[i]>2)
            throw new IllegalArgumentException("Out-of-range or unknown golden token");
        long[] shape={1,tokens.length}; long[] one={1};
        try (OnnxTensor tok=OnnxTensor.createTensor(env,LongBuffer.wrap(tokens),shape);
             OnnxTensor st=OnnxTensor.createTensor(env,LongBuffer.wrap(stress),shape);
             OnnxTensor v=OnnxTensor.createTensor(env,LongBuffer.wrap(new long[]{voice}),one);
             OnnxTensor speed=OnnxTensor.createTensor(env,FloatBuffer.wrap(new float[]{1f}),one)) {
            Map<String,OnnxTensor> inputs = new HashMap<>();
            inputs.put("tokens",tok);inputs.put("stress",st);inputs.put("voice",v);inputs.put("speed",speed);
            long started=System.nanoTime();
            try (OrtSession.Result result=session.run(inputs)) {
                float[][] audio=(float[][])result.get("audio").orElseThrow().getValue();
                long[][] frames=(long[][])result.get("durations").orElseThrow().getValue();
                if(audio.length!=1 || frames.length!=1 || frames[0].length!=tokens.length) throw new IllegalStateException("Bad output shape");
                long count=0;for(long n:frames[0]) {if(n<0 || n>400)throw new IllegalStateException("Bad token duration"); count+=n;}
                if(count<=0 || count>3000 || audio[0].length!=count*256)throw new IllegalStateException("Inconsistent audio length");
                float peak=0;double energy=0;
                for(float x:audio[0]){if(!Float.isFinite(x))throw new IllegalStateException("Nonfinite audio");peak=Math.max(peak,Math.abs(x));energy+=x*x;}
                if(peak<0.001 || peak>1 || energy<=0)throw new IllegalStateException("Silent or clipping research output");
                return new Audio(count,peak,Math.sqrt(energy/audio[0].length),audio[0],(System.nanoTime()-started)/1e9);
            }
        }
    }
    private static final class Audio {
        final long frames;final float peak;final double rms,sec;final float[] wave;
        Audio(long f,float p,double r,float[] w,double s){frames=f;peak=p;rms=r;wave=w;sec=s;}
    }
    public List<String> benchmark(InputStream fixtures,File optionalOutput) throws Exception {
        List<String> records = new ArrayList<>();
        try(BufferedReader r=new BufferedReader(new InputStreamReader(fixtures,StandardCharsets.UTF_8))){
            String row;
            while((row=r.readLine())!=null){
                if(row.isEmpty())continue;String[] fields=row.split("\t",-1);
                if(fields.length!=6 || !fields[0].matches("[a-z-]{3,30}"))throw new IllegalArgumentException("Invalid golden fixture");
                int voice=Integer.parseInt(fields[1]);
                String exact=CaireneGoldenText.exact(fields[0]);
                CairenePreparedSentence packet=CairenePreparedSentence.fromFrontend(exact,
                    CairenePreparedSentence.FRONTEND_SHA256,numbers(fields[2]),numbers(fields[3]),0);
                // Exercise the same format the future mobile frontend will hand to the graph.
                CairenePreparedSentence decoded=CairenePreparedSentence.decode(
                    new ByteArrayInputStream(packet.encode()),exact);
                Audio a=infer(decoded.tokens(),decoded.stress(),voice);
                long expected=Long.parseLong(fields[4]);double peakExpected=Double.parseDouble(fields[5]);
                if(a.frames!=expected || Math.abs(a.peak-peakExpected)>0.01)throw new IllegalStateException("Golden duration/peak mismatch: "+fields[0]);
                double audioSec=a.wave.length/24000.0;
                records.add(String.format(Locale.ROOT,"%s voice=%d frames=%d duration=%.4fs graph=%.4fs RTF=%.5f peak=%.5f rms=%.5f",fields[0],voice,a.frames,audioSec,a.sec,a.sec/audioSec,a.peak,a.rms));
                if(optionalOutput!=null){
                    if(!optionalOutput.isDirectory() && !optionalOutput.mkdirs())throw new IOException("Cannot create private output");
                    try(DataOutputStream out=new DataOutputStream(new FileOutputStream(new File(optionalOutput,fields[0]+"-"+voice+".pcm")))){
                        for(float x:a.wave){int value=(short)(x*32767f);out.writeByte(value&255);out.writeByte((value>>8)&255);}
                    }
                }
            }
        }
        if(records.size()!=10)throw new IllegalStateException("Expected exactly ten synthetic fixtures");
        return records;
    }
    @Override public void close() throws Exception {session.close();}
    public static void main(String[] args) throws Exception {
        if(args.length!=3)throw new IllegalArgumentException("model.onnx fixtures.tsv private-output-dir");
        long started=System.nanoTime();
        try(TinyVocaNeuralGraphLab lab=new TinyVocaNeuralGraphLab(new File(args[0]))) {
            System.out.printf(Locale.ROOT,"Verified graph / session init %.3fs%n",(System.nanoTime()-started)/1e9);
            for(String row:lab.benchmark(new FileInputStream(args[1]),new File(args[2])))System.out.println(row);
        }
        System.out.println("PASS 10/10 exact frame counts, bounded peaks, finite PCM");
    }
}
