package com.iamahmedgamal.reader;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Locale;

/**
 * Offline lab-only bridge from the exact Cairene frontend to the four-input neural graph.
 * It deliberately does NOT compute phonemes and cannot turn arbitrary Arabic into tokens.
 * A packet binds validated tokens/stress to exact UTF-8 source text, model and frontend identity.
 * The checksum detects corruption, not malicious modification or proof of provenance.
 */
public final class CairenePreparedSentence {
    public static final String MODEL_REVISION = "608ae27657690b44f18559a44f68b743e7c5604e";
    public static final String MODEL_SHA256 = "f3099dc042bfb9c66d0f61802c23e11c0f601102c618a751deb3dee4e8716a64";
    public static final String FRONTEND_SHA256 = "a42511df9eea08a664074c885db6a21f5db7319504b23d96e82bf79697749cf7";
    public static final int MAX_TOKENS = 150;
    public static final int SYMBOL_COUNT = 84;
    public static final int MAX_TEXT_UTF8 = 8192;
    private static final byte[] MAGIC = "RVCPKT01".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] MODEL = decodeHex(MODEL_SHA256);
    private static final byte[] FRONTEND = decodeHex(FRONTEND_SHA256);
    // magic + model hash + frontend hash + text hash + token count + arrays + checksum.
    public static final int MAX_PACKET_BYTES = 8 + 32 * 4 + 2 + 2 * MAX_TOKENS;

    private final byte[] textDigest;
    private final long[] tokens;
    private final long[] stress;
    private CairenePreparedSentence(byte[] digest, long[] tokens, long[] stress) {
        this.textDigest = digest.clone();
        this.tokens = tokens.clone();
        this.stress = stress.clone();
    }

    /** Fail closed if official frontend reports any unknown/suppressed material. */
    public static CairenePreparedSentence fromFrontend(
            String exactText, String fingerprint, long[] tokens, long[] stress, int unknownCount) {
        if (!FRONTEND_SHA256.equals(fingerprint) || unknownCount != 0)
            throw new IllegalArgumentException("Unsupported or unverified frontend result");
        byte[] digest = digest(exactUtf8(exactText));
        validate(tokens, stress);
        return new CairenePreparedSentence(digest, tokens, stress);
    }

    public long[] tokens() { return tokens.clone(); }
    public long[] stress() { return stress.clone(); }

    private static void validate(long[] ids, long[] flags) {
        if (ids == null || flags == null || ids.length < 3 || ids.length > MAX_TOKENS ||
                flags.length != ids.length || ids[0] != 1 || ids[ids.length - 1] != 2 ||
                flags[0] != 0 || flags[flags.length - 1] != 0)
            throw new IllegalArgumentException("Invalid token shape or boundaries");
        boolean content = false;
        for (int i = 0; i < ids.length; i++) {
            long id = ids[i], flag = flags[i];
            // Padding and unknown cannot be rendered. BOS/EOS appear only at the sentence edges.
            if (id <= 0 || id >= SYMBOL_COUNT || id == 4 || flag < 0 || flag > 2 ||
                    (i > 0 && i < ids.length - 1 && (id == 1 || id == 2)))
                throw new IllegalArgumentException("Invalid token or stress");
            if (i > 0 && i < ids.length - 1 && id >= 5) content = true;
        }
        if (!content) throw new IllegalArgumentException("No content tokens");
    }

    /** Exact raw text; no guessed normalization, Unicode folding, or trimming changes the cache key. */
    private static byte[] exactUtf8(String text) {
        if (text == null || text.trim().isEmpty() || text.length() > MAX_TEXT_UTF8)
            throw new IllegalArgumentException("Missing or oversized text");
        try {
            ByteBuffer b = StandardCharsets.UTF_8.newEncoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .encode(CharBuffer.wrap(text));
            if (b.remaining() > MAX_TEXT_UTF8) throw new IllegalArgumentException("Text too large");
            byte[] out = new byte[b.remaining()];
            b.get(out);
            return out;
        } catch (CharacterCodingException e) {
            throw new IllegalArgumentException("Invalid Unicode text", e);
        }
    }

    public byte[] encode() throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream(MAX_PACKET_BYTES);
        DataOutputStream out = new DataOutputStream(buffer);
        out.write(MAGIC); out.write(MODEL); out.write(FRONTEND); out.write(textDigest);
        out.writeShort(tokens.length);
        for (long id : tokens) out.writeByte((int)id);
        for (long flag : stress) out.writeByte((int)flag);
        out.flush();
        byte[] body = buffer.toByteArray();
        out.write(digest(body)); out.flush();
        return buffer.toByteArray();
    }

    /** Bounded input: even a corrupted or oversize cache cannot allocate giant token arrays. */
    public static CairenePreparedSentence decode(InputStream input, String expectedExactText) throws IOException {
        ByteArrayOutputStream raw = new ByteArrayOutputStream(MAX_PACKET_BYTES);
        byte[] buf = new byte[128];
        // One extra byte detects trailing content and oversized streams.
        while (raw.size() <= MAX_PACKET_BYTES) {
            int n = input.read(buf, 0, Math.min(buf.length, MAX_PACKET_BYTES + 1 - raw.size()));
            if (n == -1) break;
            if (n == 0) {
                int one = input.read();
                if (one == -1) break;
                raw.write(one);
            } else raw.write(buf, 0, n);
        }
        byte[] data = raw.toByteArray();
        if (data.length > MAX_PACKET_BYTES || data.length < 8 + 32 * 4 + 2 + 6)
            throw new IOException("Invalid bounded packet size");
        byte[] body = Arrays.copyOf(data, data.length - 32);
        if (!MessageDigest.isEqual(digest(body), Arrays.copyOfRange(data, body.length, data.length)))
            throw new IOException("Packet checksum mismatch");
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(body));
        byte[] magic = new byte[8], model = new byte[32], frontend = new byte[32], text = new byte[32];
        in.readFully(magic); in.readFully(model); in.readFully(frontend); in.readFully(text);
        if (!Arrays.equals(magic, MAGIC) || !Arrays.equals(model, MODEL) ||
                !Arrays.equals(frontend, FRONTEND) ||
                !MessageDigest.isEqual(text, digest(exactUtf8(expectedExactText))))
            throw new IOException("Packet version, frontend, model, or source text mismatch");
        int n = in.readUnsignedShort();
        if (n < 3 || n > MAX_TOKENS || in.available() != 2 * n)
            throw new IOException("Invalid token count or trailing bytes");
        long[] ids = new long[n], flags = new long[n];
        for (int i = 0; i < n; i++) ids[i] = in.readUnsignedByte();
        for (int i = 0; i < n; i++) flags[i] = in.readUnsignedByte();
        try { validate(ids, flags); }
        catch (IllegalArgumentException e) { throw new IOException("Invalid token packet", e); }
        return new CairenePreparedSentence(text, ids, flags);
    }

    /** Private lab cache key is version-scoped and never includes raw sentences in filenames. */
    public static String cacheKey(String exactText) {
        MessageDigest sha = newDigest();
        sha.update(MAGIC); sha.update(MODEL); sha.update(FRONTEND); sha.update(exactUtf8(exactText));
        return hex(sha.digest());
    }
    private static MessageDigest newDigest() {
        try { return MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException e) { throw new AssertionError(e); }
    }
    private static byte[] digest(byte[] data) { return newDigest().digest(data); }
    private static byte[] decodeHex(String s) {
        byte[] out = new byte[s.length() / 2];
        for (int i = 0; i < out.length; i++) out[i] = (byte)Integer.parseInt(s.substring(2*i,2*i+2),16);
        return out;
    }
    private static String hex(byte[] bytes) {
        StringBuilder out = new StringBuilder();
        for (byte b : bytes) out.append(String.format(Locale.ROOT, "%02x", b & 255));
        return out.toString();
    }
}
