package com.iamahmedgamal.reader;

/** Exact original synthetic inputs from probe-tiny-voca-neural.py at 2ffcc924. */
public final class CaireneGoldenText {
    private CaireneGoldenText() {}
    public static String exact(String label) {
        switch (label) {
            case "egy-neutral": return "النهارده صحيت بدري وفتحت الشباك، لقيت الشارع هادي والجو حلو أوي.";
            case "egy-question": return "إنت نسيت الكتاب عندي ولا هتيجي تاخده بكرة؟ استنى شوية، أنا راجع دلوقتي!";
            case "mixed": return "عندي meeting بكرة الساعة 10، وعايز أراجع الـ presentation قبل ما أبعت الـ email.";
            case "msa-challenge": return "في صباح يوم جديد، استيقظ الطفل على صوت المطر المتساقط فوق نافذة غرفته.";
            case "english-challenge": return "The quiet library opens at eight, and a new chapter is waiting for us.";
            default: throw new IllegalArgumentException("Unknown synthetic fixture");
        }
    }
}
